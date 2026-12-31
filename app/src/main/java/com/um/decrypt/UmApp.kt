package com.um.decrypt

import android.app.Application
import android.content.Context
import java.io.File
import com.um.decrypt.core.DecryptEngine
import com.um.decrypt.core.SettingsStore
import com.um.decrypt.core.TaskQueue
import com.um.decrypt.core.TaskStore
import com.um.decrypt.decrypt.DecryptorRegistry
import com.um.decrypt.decrypt.KugouKggDecryptor
import com.um.decrypt.decrypt.KuwoDecryptor
import com.um.decrypt.keys.AndroidSqliteDbReader
import com.um.decrypt.keys.KeyVault
import com.um.decrypt.keys.KugouKeyRepository
import com.um.decrypt.keys.RootKeyReader
import com.um.decrypt.keys.SqliteKeyImporter
import com.um.decrypt.keys.SqliteKeyStore
import com.um.decrypt.keys.KuwoKeyRepository
import com.um.decrypt.output.OutputDirectoryResolver
import com.um.decrypt.output.SafOutput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 极简手工 DI：一个进程一个容器，M1 不引入依赖注入框架。 */
class AppContainer(context: Context) {
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings: SettingsStore = SettingsStore(context)
    val safOutput: SafOutput = SafOutput(context)
    val outputDirResolver: OutputDirectoryResolver = OutputDirectoryResolver()

    val rootReader: RootKeyReader = RootKeyReader()

    val kugouVault: KeyVault = KeyVault(context)
    val kugouKeys: KugouKeyRepository = KugouKeyRepository(
        settings = settings,
        rootReader = rootReader,
        vault = kugouVault,
    )

    val kuwoVault: KeyVault = KeyVault(
        context = context,
        fileName = "kuwo_keys.bin",
        alias = "um_kuwo_keys",
    )
    val kuwoKeys: KuwoKeyRepository = KuwoKeyRepository(
        settings = settings,
        rootReader = rootReader,
        vault = kuwoVault,
    )

    val sqliteKeys: SqliteKeyStore = SqliteKeyStore(
        allowKeyDiskCache = { settings.allowKeyDiskCache },
        importer = SqliteKeyImporter(
            tempRoot = File(context.cacheDir, "keys"),
            reader = AndroidSqliteDbReader,
        ),
        vault = KeyVault(
            context = context,
            fileName = "sqlite_keys.bin",
            alias = "um_sqlite_keys",
        ),
    )

    val registry: DecryptorRegistry = DecryptorRegistry(
        extra = listOf(
            KugouKggDecryptor(kugouKeys),
            KuwoDecryptor(kuwoKeys),
        ),
    )

    val engine: DecryptEngine = DecryptEngine(context, safOutput, registry, settings, outputDirResolver)
    val queue: TaskQueue = TaskQueue(TaskStore(context), engine, scope)
}

class UmApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
