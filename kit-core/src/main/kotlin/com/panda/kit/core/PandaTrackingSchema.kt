package com.panda.kit.core

import androidx.annotation.Keep

@Keep
public object PandaTrackingEvents {
    public const val SCREEN_VIEW: String = "screen_view"
    public const val UI_CLICK: String = "ui_click"
    public const val SDK_ERROR: String = "sdk_error"
}

@Keep
public object PandaTrackingParams {
    public const val SCREEN_NAME: String = "screen_name"
    public const val SCREEN_CLASS: String = "screen_class"
    public const val ELEMENT_NAME: String = "element_name"
    public const val SOURCE: String = "source"
    public const val ERROR_CODE: String = "error_code"
    public const val ERROR_MESSAGE: String = "message"
    public const val UI_MODE: String = "ui_mode"
}
