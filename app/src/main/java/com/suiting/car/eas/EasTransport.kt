// S-28 EAS 方控/HUD 传输层。机制学 KuPlay mediacenter（本仓用户自有实现，
// 协议契约源自实车验证的 ECARX EAS Framework 线上格式），独立编写：
// 连 com.ecarx.sdk.openapi 的 EASFRAMEWORK 服务，手拼 Parcel 调
// IEASFrameworkService.call（transaction 4）/ asyncBinderCall（6），
// 失败扫描 1..40 自发现。非 ECARX 设备 bind 失败即整体休眠，零副作用。
package com.suiting.car.eas

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import android.util.Log

internal object EasLog {
    fun log(msg: String) {
        Log.i("SuiTingEas", msg)
    }
}

internal object EasTransport {
    private const val ACTION = "com.ecarx.easframework.intent.action.EASFRAMEWORK"
    private const val SERVICE_PKG = "com.ecarx.sdk.openapi"
    private const val DEFAULT_CALL_CODE = 4
    private const val ASYNC_BINDER_CODE = 6
    private val PROBE_REQ = byteArrayOf(0x08, 0x00)
    private val EMPTY_ATTACH = ByteArray(0)

    @Volatile
    private var binder: IBinder? = null

    @Volatile
    var everConnected = false
        private set

    @Volatile
    private var descriptor: String? = null

    @Volatile
    private var callCode = 0

    @Volatile
    private var bound = false

    @Volatile
    private var bindFailedLogged = false

    private val lock = Any()

    private class Ret(val data: ByteArray?, val binder: IBinder?)

    /** 幂等连接，最多等 3 秒；调用方须在后台线程（回调在主线程投递）。 */
    fun connectAndWait(ctx: Context?): Boolean {
        if (ready()) return true
        if (ctx == null) return false
        if (!bound) {
            synchronized(lock) {
                if (!bound) {
                    val ok = runCatching {
                        val intent = Intent(ACTION).setPackage(SERVICE_PKG)
                        ctx.applicationContext.bindService(intent, conn, Context.BIND_AUTO_CREATE)
                    }.getOrDefault(false)
                    bound = ok
                    if (!ok) {
                        if (!bindFailedLogged) {
                            bindFailedLogged = true
                            EasLog.log("[eas] bindService 失败（非 ECARX 车机属预期，休眠）")
                        }
                        return false
                    }
                    EasLog.log("[eas] bindService -> true")
                }
            }
        }
        val deadline = System.currentTimeMillis() + 3000L
        while (binder == null && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(50L)
            } catch (_: InterruptedException) {
            }
        }
        if (binder == null && bound) {
            // bind 受理但服务不回调（冷启动未就绪）：解绑复位允许重试。
            synchronized(lock) {
                if (binder == null && bound) {
                    bound = false
                    runCatching { ctx.applicationContext.unbindService(conn) }
                    EasLog.log("[eas] 连接超时已解绑，等待重试")
                }
            }
        }
        return ready()
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binder = service
            everConnected = true
            descriptor = runCatching { service?.interfaceDescriptor }.getOrNull()
            EasLog.log("[eas] 已连接 descriptor=$descriptor")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder = null
            bound = false
            EasLog.log("[eas] 服务断开，下次调用重新 bind")
        }
    }

    fun ready(): Boolean = binder?.isBinderAlive == true

    /** 取媒体中心主 Binder（IMediaCenterSvc）；默认码失败时自发现后重试一次。 */
    fun mediaCenterBinder(ctx: Context?): IBinder? {
        if (!connectAndWait(ctx)) return null
        val first = transact(
            if (callCode > 0) callCode else DEFAULT_CALL_CODE,
            "mediacenter", "MediaCenterAPI", "getMainBinder",
            "NoParam".toByteArray(), EMPTY_ATTACH, null,
        )
        if (first?.binder != null) return first.binder
        callCode = 0
        val found = discover()
        if (found > 0) {
            return transact(
                found, "mediacenter", "MediaCenterAPI", "getMainBinder",
                "NoParam".toByteArray(), EMPTY_ATTACH, null,
            )?.binder
        }
        return null
    }

    /** asyncBinderCall：多带一个 Binder（updateZoneId/registerEx 走这里）。 */
    fun asyncBinderCall(
        ctx: Context?,
        service: String,
        module: String,
        method: String,
        param: ByteArray,
        extra: IBinder,
    ): Boolean {
        if (!connectAndWait(ctx)) return false
        return transact(ASYNC_BINDER_CODE, service, module, method, param, EMPTY_ATTACH, extra) != null
    }

    private fun discover(): Int {
        synchronized(lock) {
            if (callCode > 0) return callCode
            if (binder == null) return 0
            for (c in 1..40) {
                val r = transact(
                    c, "mediacenter", "media_session_controller",
                    "getAppSourceConfig", PROBE_REQ, null, null,
                )
                if (r?.data != null && r.data.isNotEmpty()) {
                    callCode = c
                    EasLog.log("[eas] 自发现 transaction code=$c")
                    return c
                }
            }
        }
        EasLog.log("[eas] 未自发现 transaction code")
        return 0
    }

    /**
     * request Parcel：interfaceToken + int(1) + service/module/method +
     * byte[](param) + byte[](attach) [+ strongBinder(extra)]；
     * reply：exception + int(has) + int(code) + String + byte[] + String(retClass)
     * + int(code) + String + byte[](data) + IBinder。两层 code 均 200 取 data/binder。
     */
    private fun transact(
        code: Int,
        service: String,
        module: String,
        method: String,
        param: ByteArray,
        attach: ByteArray?,
        extra: IBinder?,
    ): Ret? {
        val b = binder ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            descriptor?.let { data.writeInterfaceToken(it) }
            data.writeInt(1)
            data.writeString(service)
            data.writeString(module)
            data.writeString(method)
            data.writeByteArray(param)
            data.writeByteArray(attach)
            extra?.let { data.writeStrongBinder(it) }
            check(b.transact(code, data, reply, 0)) { "transact($code) false" }
            reply.readException()
            check(reply.readInt() != 0) { "_result null" }
            val topCode = reply.readInt()
            reply.readString()
            reply.createByteArray()
            val retCls = reply.readString()
            if (retCls == null || topCode != 200) {
                EasLog.log("[eas] $method 失败 topCode=$topCode")
                null
            } else {
                val subCode = reply.readInt()
                reply.readString()
                val payload = reply.createByteArray()
                val sub = reply.readStrongBinder()
                if (subCode != 200) {
                    EasLog.log("[eas] $method 失败 subCode=$subCode")
                    null
                } else {
                    Ret(payload, sub)
                }
            }
        } catch (t: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
