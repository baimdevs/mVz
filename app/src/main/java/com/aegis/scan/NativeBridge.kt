package com.aegis.scan

object NativeBridge {
    init {
        System.loadLibrary("aegis_core")
        System.loadLibrary("aegis_fs")
    }
    external fun loadDb(dbPath: String): Boolean
    external fun scanFile(filePath: String): Boolean
    external fun listFiles(rootPath: String): Array<String>?
}
