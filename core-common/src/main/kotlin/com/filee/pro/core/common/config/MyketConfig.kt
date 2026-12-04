package com.filee.pro.core.common.config

/**
 * نشانی‌های رسمی انتشار در مایکت.
 * نشانی صفحه محصول وب پس از انتشار رسمی در این پیکربندی ثبت می‌شود (بدون نشانی جعلی).
 */
object MyketConfig {
    const val DEVELOPER_PAGE_URL: String = "https://myket.ir/developer/dev-36089"
    const val MYKET_APP_DEEP_LINK: String = "myket://details?id=${AppIdentityConfig.APPLICATION_ID}"
    const val MYKET_COMMENT_DEEP_LINK: String = "myket://comment?id=${AppIdentityConfig.APPLICATION_ID}"

    /** تا پیش از انتشار نهایی و دریافت شناسه رسمی وب، مقدار null است تا لینک ساختگی ایجاد نشود. */
    val PRODUCT_WEB_URL: String? = null
}
