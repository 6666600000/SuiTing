// 规格出处：rust/src/kugou/session.rs（默认值/normalize/update_auth/logout/derive_device_identity）。
// session_store.rs 的文件落盘不在本批范围（Android 侧由上层决定存储）。
package com.suiting.car.kugou

import java.util.UUID

/**
 * session.rs KgSession：设备身份（dfid/mid/uuid/install_*）+ 登录态
 * （userid/token/vip_type/vip_token/t1）。匿名：userid="0"、token=""、dfid="-"。
 */
class KgSession(
    var userid: String = "0",
    var token: String = "",
    var vipType: String = "0",
    var vipToken: String = "",
    var dfid: String = "-",
    var mid: String = "-",
    var uuid: String = "-",
    var installDev: String = "",
    var installMac: String = "",
    var installGuid: String = "",
    var t1: String = "",
) {
    /** session.rs is_logged_in：userid 非 "0" 且 token 非空。 */
    val isLoggedIn: Boolean get() = userid != "0" && token.isNotEmpty()

    /**
     * session.rs normalize：补齐缺失设备指纹，mid 缺失/占位/过短时用 install_guid 派生；
     * dfid 为空补 "-"，dfid 为 "-" 时 uuid 强制 "-"。
     * UUID simple 格式 = 32 位无连字符小写 hex（session.rs Uuid::new_v4().simple()）。
     */
    fun normalize() {
        if (installGuid.isEmpty()) installGuid = UUID.randomUUID().toString().replace("-", "")
        if (installMac.isEmpty()) installMac = UUID.randomUUID().toString().replace("-", "")
        if (installDev.isEmpty()) installDev = KgCrypto.randomString(16)
        if (mid.isEmpty() || mid == "-" || mid.length < 30) {
            mid = KgCrypto.calcNewMid(installGuid)
        }
        if (dfid.isEmpty()) dfid = "-"
        if (dfid == "-") uuid = "-"
    }

    /** session.rs update_auth：登录成功写回凭证。 */
    fun updateAuth(userid: String, token: String, vipType: String, vipToken: String, t1: String) {
        this.userid = userid
        this.token = token
        this.vipType = vipType
        this.vipToken = vipToken
        this.t1 = t1
    }

    /** session.rs logout：清空凭证 + 重置 dfid，保留 install 设备指纹（mid/uuid 不动，与原版一致）。 */
    fun logout() {
        userid = "0"
        token = ""
        vipType = "0"
        vipToken = ""
        t1 = ""
        dfid = "-"
    }

    companion object {
        /**
         * session.rs derive_device_identity：mid = calcNewMid(d5_dfid)，
         * uuid = md5(d5_dfid + mid)。dfid 可为 "-"（transport 现算，不读 session.mid）。
         */
        fun deriveDeviceIdentity(d5Dfid: String): Pair<String, String> {
            val mid = KgCrypto.calcNewMid(d5Dfid)
            val uuid = KgCrypto.md5Str(d5Dfid + mid)
            return mid to uuid
        }
    }
}
