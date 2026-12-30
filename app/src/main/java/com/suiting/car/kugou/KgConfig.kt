// 规格出处：rust/src/kugou/config.rs（酷狗协议硬编码常量，错一个字节签名全崩，不可随意修改）。
package com.suiting.car.kugou

/** 对应 config.rs 全部常量；每项注明 config.rs 中的来源字段名。 */
object KgConfig {
    /** config.rs APP_ID（KuGouConfig.AppId，Lite 客户端） */
    const val APP_ID = "3116"

    /** config.rs CLIENT_VER（KuGouConfig.ClientVer） */
    const val CLIENT_VER = "11440"

    /** config.rs VERSION（KuGouConfig.Version） */
    const val VERSION = "11440"

    /** config.rs OFFICIAL_APP_ID（正式版 Android，评论/听歌识曲） */
    const val OFFICIAL_APP_ID = "1005"

    /** config.rs OFFICIAL_CLIENT_VER */
    const val OFFICIAL_CLIENT_VER = "20489"

    /** config.rs USER_AGENT */
    const val USER_AGENT = "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi"

    // ===== 签名 salts（config.rs）=====
    /** config.rs LITE_SALT —— Default / V5 / Register 主 salt */
    const val LITE_SALT = "LnT6xpN3khm36zse0QzvmgTZ3waWdRSA"

    /** config.rs OFFICIAL_SALT —— OfficialAndroid salt */
    const val OFFICIAL_SALT = "OIlwieks28dk2k092lksi2UIkp"

    /** config.rs V5_KEY_SALT —— V5 播放链接额外 key 参数的 salt */
    const val V5_KEY_SALT = "185672dd44712f60bb1736df5a377e82"

    /** config.rs WEB_SIGNATURE_SALT —— Web（扫码登录/迷你乐库）salt */
    const val WEB_SIGNATURE_SALT = "NVPh5oo715z5DIWAeQlhMDsWXXQV4hwt"

    // ===== 设备身份占位符（config.rs）=====
    /** config.rs DFID_PLACEHOLDER，真实 dfid 由 register/dev 拿 */
    const val DFID_PLACEHOLDER = "-"

    /** config.rs MID_PLACEHOLDER */
    const val MID_PLACEHOLDER = ""

    /** config.rs UUID_PLACEHOLDER */
    const val UUID_PLACEHOLDER = "-"

    // ===== 固定反风控 header（config.rs，transport 始终注入）=====
    const val KG_RC = "1"
    const val KG_THASH = "5d816a0"
    const val KG_REC = "1"
    const val KG_RF = "B9EDA08A64250DEFFBCADDEE00F8F25F"

    // ===== 评论业务 code（config.rs）=====
    const val COMMENT_SONG_CODE = "fc4be23b4e972707f36b8a828a93ba8a"
    const val COMMENT_PLAYLIST_CODE = "ca53b96fe5a1d9c22d71c8f522ef7c4f"
    const val COMMENT_ALBUM_CODE = "94f1792ced1df89aa68a7939eaf2efca"

    // ===== RSA 公钥（config.rs，1024 位，指数 65537）=====
    /** config.rs PUBLIC_LITE_RSA_KEY_PEM（Lite，默认，登录 pk 用） */
    const val PUBLIC_LITE_RSA_KEY_PEM =
        "-----BEGIN PUBLIC KEY-----\n" +
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDECi0Np2UR87scwrvTr72L6oO01rBbbBPriSDFPxr3Z5syug0O24QyQO8bg27+0+4kBzTBTBOZ/WWU0WryL1JSXRTXLgFVxtzIY41Pe7lPOgsfTCn5kZcvKhYKJesKnnJDNr5/abvTGf+rHG3YRwsCHcQ08/q6ifSioBszvb3QiwIDAQAB\n" +
            "-----END PUBLIC KEY-----"

    /** config.rs PUBLIC_RSA_KEY_PEM（正式版，isLite=false 时用） */
    const val PUBLIC_RSA_KEY_PEM =
        "-----BEGIN PUBLIC KEY-----\n" +
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDIAG7QOELSYoIJvTFJhMpe1s/gbjDJX51HBNnEl5HXqTW6lQ7LC8jr9fWZTwusknp+sVGzwd40MwP6U5yDE27M/X1+UR4tvOGOqp94TJtQ1EPnWGWXngpeIW5GxoQGao1rmYWAu6oi1z9XkChrsUdC6DJE5E221wf/4WLFxwAtRQIDAQAB\n" +
            "-----END PUBLIC KEY-----"

    /** config.rs DEFAULT_GATEWAY */
    const val DEFAULT_GATEWAY = "https://gateway.kugou.com"
}
