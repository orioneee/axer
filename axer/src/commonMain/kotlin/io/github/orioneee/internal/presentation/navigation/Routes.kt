package io.github.orioneee.internal.presentation.navigation

internal enum class Routes(val route: String) {
    REQUESTS_FLOW("requests_flow"),
    EXCEPTIONS_FLOW("exceptions_flow"),
    DATABASE_FLOW("database_flow"),
    STORAGE_FLOW("storage_flow"),

    REQUESTS_LIST("requests_list"),
    REQUEST_DETAIL("request_detail"),
    SANDBOX("sandbox"),
    MOCKS("mocks"),
    MOCK_RULE("mock_rule"),

    EXCEPTIONS_LIST("exceptions_list"),
    EXCEPTION_DETAIL("exception_detail"),

    LOG_VIEW("log_view"),

    TABLES_LIST("tables_list"),
    TABLE_DETAILS("table_details"),
    RAW_QUERY("raw_query"),
    ALL_QUERIES("all_queries"),

    STORAGE_LIST("storage_list"),
    STORAGE_DETAIL("storage_detail"),

    REMOTE("remote"),
}

internal fun encodeRouteArgument(value: String): String =
    value.encodeToByteArray().joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

internal fun decodeRouteArgument(encoded: String): String? = runCatching {
    ByteArray(encoded.length / 2) { encoded.substring(it * 2, it * 2 + 2).toInt(16).toByte() }.decodeToString()
}.getOrNull()
