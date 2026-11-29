package com.Night5449791.LSPrivilegePlus.shell

import rikka.shizuku.Shizuku

/**
 * Shizuku 13.x hides newProcess from Kotlin. The Java method still exists and
 * is callable in debug builds; reflection keeps this module free of AIDL.
 */
internal object ShizukuProcess {
    private val method by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        ).apply { isAccessible = true }
    }

    fun newProcess(command: Array<String>, env: Array<String>?, dir: String?): Process {
        return method.invoke(null, command, env, dir) as Process
    }
}
