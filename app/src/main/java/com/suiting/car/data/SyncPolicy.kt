package com.suiting.car.data

/**
 * 同步开关门控（自查 B 段，高严重度 6）：「同步歌单与收藏」
 * 关掉后所有自动刷新入口真停（启动/进页/登录成功后的
 * refreshAll 与 refreshPlaylists 不发请求）；用户显式动作
 * （资料库同步键、错误重试、打开开关当下、新建/收藏等
 * 变更后的列表回读）属手动同步，仍放行——否则开关关掉后
 * 同步键变假控件。纯函数，单测覆盖开关两态。
 */
fun shouldSync(syncEnabled: Boolean, manual: Boolean): Boolean =
    manual || syncEnabled
