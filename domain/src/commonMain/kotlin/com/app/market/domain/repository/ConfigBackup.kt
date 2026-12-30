package com.app.market.domain.repository

interface ConfigBackup {
    suspend fun exportJson(): String
    fun prepareRestore(json: String): ConfigRestore
}

class ConfigRestore(val count: Int, val apply: suspend () -> Unit)
