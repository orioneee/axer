package io.github.orioneee.gradle

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

const val HOOKS = "io/github/orioneee/internal/capture/AxerCapture"
private const val KTOR_OKHTTP = "io.ktor.client.engine.okhttp."
private const val CLIENT = "okhttp3/OkHttpClient"
private const val BUILDER = "okhttp3/OkHttpClient\$Builder"
private const val KTOR = "io/ktor/client/HttpClient"
private const val SOCKET_ARGS = "Lokhttp3/Request;Lokhttp3/WebSocketListener;)Lokhttp3/WebSocket;"
private const val CAPTURE = "io/github/orioneee/internal/capture/"
const val ERROR_HOOKS = "${CAPTURE}AxerErrorCapture"
const val SERVER_HOOKS = "${CAPTURE}AxerServerCapture"
const val DATASTORE_HOOKS = "${CAPTURE}AxerDataStoreCapture"
private const val CONTEXT_PROVIDER = "io.github.orioneee.internal.AxerContextProvider"
private const val ROOM_BUILDER = "androidx/room/RoomDatabase\$Builder"
private const val PREFERENCES = "java/util/prefs/Preferences"
private const val DATASTORE_FACTORY = "androidx.datastore.preferences.core.PreferenceDataStoreFactory"
private const val FUNCTION = "Lkotlin/jvm/functions/Function0;"
private const val DATASTORE = "Landroidx/datastore/core/DataStore;"
private const val DATASTORE_CREATE = "(Landroidx/datastore/core/handlers/ReplaceFileCorruptionHandler;" +
        "Ljava/util/List;Lkotlinx/coroutines/CoroutineScope;$FUNCTION)$DATASTORE"
private const val ENCRYPTED_PREFERENCES = "androidx.security.crypto.EncryptedSharedPreferences"
private const val SHARED_PREFERENCES = "Landroid/content/SharedPreferences;"
private const val CRONET_HOOKS = "io/github/orioneee/internal/capture/AxerCronetCapture"
private const val MAPBOX_HOOKS = "io/github/orioneee/internal/mapbox/MapboxCapture"
private const val MAPBOX_INITIALIZER = "com.mapbox.common.MapboxSDKCommonInitializerImpl"
private const val CRONET = "org/chromium/net/"
private val CRONET_CLASSES = mapOf(
    "CronetEngine" to "CronetEngine",
    "ExperimentalCronetEngine" to "CronetEngine",
    "UrlRequest" to "UrlRequest",
    "ExperimentalUrlRequest" to "UrlRequest",
    "UrlRequest\$Builder" to "UrlRequest\$Builder",
    "ExperimentalUrlRequest\$Builder" to "UrlRequest\$Builder",
)
private val CRONET_CALLS = setOf(
    "CronetEngine.newUrlRequestBuilder",
    "UrlRequest\$Builder.setHttpMethod",
    "UrlRequest\$Builder.addHeader",
    "UrlRequest\$Builder.setUploadDataProvider",
    "UrlRequest\$Builder.build",
    "UrlRequest.start",
    "UrlRequest.read",
)
private val ROOM_BUILDER_CALLS = mapOf(
    "build" to setOf("()Landroidx/room/RoomDatabase;"),
    "openHelperFactory" to setOf("(Landroidx/sqlite/db/SupportSQLiteOpenHelper\$Factory;)L$ROOM_BUILDER;"),
    "setQueryCallback" to setOf(
        "(Landroidx/room/RoomDatabase\$QueryCallback;Ljava/util/concurrent/Executor;)L$ROOM_BUILDER;",
        "(Lkotlin/coroutines/CoroutineContext;Landroidx/room/RoomDatabase\$QueryCallback;)L$ROOM_BUILDER;",
    ),
)
private val GENERATED = setOf("inlined", "ComposableSingletons")
private val KTOR_OWNERS = setOf(KTOR, "io/ktor/client/HttpClientKt", "io/ktor/client/HttpClientJvmKt")

fun isAppClass(name: String) =
    listOf("io.github.orioneee.", "io.ktor.", "okhttp3.", "org.chromium.", "com.google.net.cronet.okhttptransport.").none(name::startsWith)

fun isInstrumentable(name: String) =
    isAppClass(name) || name.startsWith(KTOR_OKHTTP) || name == CONTEXT_PROVIDER

class ClientVisitor(
    next: ClassVisitor,
    private val className: String,
    private val features: Set<Feature>,
    private val servers: ServersConfig? = null,
    private val owner: String = className,
) : ClassVisitor(Opcodes.ASM9, next) {
    private val okHttp = Feature.OkHttp in features
    private val ktor = Feature.Ktor in features
    private val cronet = Feature.Cronet in features
    private val mapbox = Feature.Mapbox in features
    private val isDataStoreFactory = Feature.DataStore in features && className == DATASTORE_FACTORY
    private val isRoomApp = !className.startsWith("androidx.")
    private val isMapboxRecorded = mapbox && className.startsWith("com.mapbox.")
    private val isKtorEngine = className.startsWith(KTOR_OKHTTP)
    private var superName: String? = null
    private var file: String? = null

    override fun visit(
        version: Int, access: Int, name: String, signature: String?, superName: String?, interfaces: Array<out String>?,
    ) {
        this.superName = superName
        super.visit(version, access, name, signature, superName, interfaces)
    }

    override fun visitSource(source: String?, debug: String?) {
        file = source
        super.visitSource(source, debug)
    }

    override fun visitMethod(
        access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<out String>?,
    ): MethodVisitor = Method(name, descriptor, super.visitMethod(access, name, descriptor, signature, exceptions))

    private inner class Method(
        private val method: String,
        descriptor: String,
        next: MethodVisitor,
    ) : MethodVisitor(Opcodes.ASM9, next) {
        private val isMapboxStart = mapbox && className == MAPBOX_INITIALIZER && method == "create" &&
                descriptor.endsWith(")Lcom/mapbox/common/MapboxSDKCommon;")
        private val isAxerStart = className == CONTEXT_PROVIDER && method == "onCreate"
        private val isDataStoreCreate = isDataStoreFactory && method == "create" && descriptor == DATASTORE_CREATE
        private val isEncryptedCreate = Feature.EncryptedPreferences in features && className == ENCRYPTED_PREFERENCES &&
                method == "create" && descriptor.startsWith("(Ljava/lang/String;") && descriptor.endsWith(")$SHARED_PREFERENCES")
        private var line = 0

        override fun visitCode() {
            super.visitCode()
            if (isDataStoreCreate) {
                visitVarInsn(Opcodes.ALOAD, 4)
                super.visitMethodInsn(Opcodes.INVOKESTATIC, DATASTORE_HOOKS, "wrap", "($FUNCTION)$FUNCTION", false)
                visitVarInsn(Opcodes.ASTORE, 4)
            }
        }

        override fun visitLineNumber(line: Int, start: Label) {
            this.line = line
            super.visitLineNumber(line, start)
        }

        override fun visitInsn(opcode: Int) {
            if (isMapboxStart && opcode == Opcodes.ARETURN) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, MAPBOX_HOOKS, "install", "()V", false)
            }
            if (isAxerStart && opcode == Opcodes.IRETURN) {
                if (Feature.ErrorHandler in features) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, ERROR_HOOKS, "install", "()V", false)
                }
                if (servers != null) {
                    servers.values().forEach { super.visitLdcInsn(if (it is Boolean) (if (it) 1 else 0) else it) }
                    super.visitMethodInsn(
                        Opcodes.INVOKESTATIC, SERVER_HOOKS, "start", "(Ljava/lang/String;ZIZZZIZZ)V", false,
                    )
                }
            }
            if (isDataStoreCreate && opcode == Opcodes.ARETURN) {
                visitVarInsn(Opcodes.ALOAD, 4)
                super.visitMethodInsn(Opcodes.INVOKESTATIC, DATASTORE_HOOKS, "attach", "($DATASTORE$FUNCTION)$DATASTORE", false)
            }
            if (isEncryptedCreate && opcode == Opcodes.ARETURN) {
                visitVarInsn(Opcodes.ALOAD, 0)
                super.visitMethodInsn(
                    Opcodes.INVOKESTATIC, "${CAPTURE}AxerEncryptedPreferencesCapture", "register",
                    "(${SHARED_PREFERENCES}Ljava/lang/String;)$SHARED_PREFERENCES", false,
                )
            }
            super.visitInsn(opcode)
        }

        override fun visitMaxs(maxStack: Int, maxLocals: Int) = super.visitMaxs(maxStack + 1, maxLocals)

        override fun visitMethodInsn(
            opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean,
        ) {
            fun original() = super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
            val isBuild = owner == BUILDER && name == "build" && descriptor == "()L$CLIENT;"
            val isConstructor = opcode == Opcodes.INVOKESPECIAL && name == "<init>"
            val isSuperCall = method == "<init>" && superName == owner
            val cronetClass = CRONET_CLASSES[owner.removePrefix(CRONET)]

            when {
                mapbox && owner == "com/mapbox/common/HttpServiceFactory" && name == "setHttpServiceInterceptor" ->
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, MAPBOX_HOOKS, name, descriptor, false)
                isMapboxRecorded -> original()
                isKtorEngine -> if (isBuild && ktor) hook("buildForKtor", "(L$BUILDER;)L$CLIENT;") else original()
                okHttp && isBuild -> {
                    site()
                    hook("build", "(L$BUILDER;Ljava/lang/String;)L$CLIENT;")
                }
                okHttp && isConstructor && owner == CLIENT && descriptor == "()V" && !isSuperCall -> {
                    original()
                    site()
                    hook("okHttp", "(L$CLIENT;Ljava/lang/String;)L$CLIENT;")
                }
                okHttp && opcode != Opcodes.INVOKESPECIAL && name == "newWebSocket" && descriptor == "($SOCKET_ARGS" &&
                        (owner == CLIENT || owner == "okhttp3/WebSocket\$Factory") ->
                    hook("newWebSocket", "(Lokhttp3/WebSocket\$Factory;$SOCKET_ARGS")
                ktor && owner in KTOR_OWNERS &&
                        (descriptor.endsWith(")L$KTOR;") || isConstructor && !isSuperCall) -> {
                    original()
                    site()
                    hook("ktor", "(L$KTOR;Ljava/lang/String;)L$KTOR;")
                }
                cronet && opcode == Opcodes.INVOKEVIRTUAL && "$cronetClass.$name" in CRONET_CALLS ->
                    cronetHook(cronetClass!!, name, descriptor)
                owner == ROOM_BUILDER && opcode == Opcodes.INVOKEVIRTUAL && isRoomApp &&
                        roomHooks(name, descriptor) != null -> {
                    super.visitMethodInsn(
                        Opcodes.INVOKESTATIC, roomHooks(name, descriptor), name, "(L$ROOM_BUILDER;${descriptor.drop(1)}", false,
                    )
                }
                Feature.Preferences in features && owner == PREFERENCES && name == "node" ->
                    preferencesHook(name, "(L$PREFERENCES;${descriptor.drop(1)}")
                Feature.Preferences in features && owner == PREFERENCES && name.endsWith("NodeForPackage") ->
                    preferencesHook(name, descriptor)
                else -> original()
            }
        }

        private fun roomHooks(name: String, descriptor: String) = when {
            Feature.Room in features && name == "setDriver" -> "${CAPTURE}AxerRoomCapture"
            Feature.RoomBuilder in features && descriptor in ROOM_BUILDER_CALLS[name].orEmpty() ->
                "${CAPTURE}AxerRoomBuilderCapture"
            else -> null
        }

        private fun preferencesHook(name: String, descriptor: String) =
            super.visitMethodInsn(Opcodes.INVOKESTATIC, "${CAPTURE}AxerPreferencesCapture", name, descriptor, false)

        private fun cronetHook(receiver: String, name: String, descriptor: String) {
            val isRequest = name == "newUrlRequestBuilder"
            if (isRequest) site()
            val arguments = descriptor.substring(1, descriptor.indexOf(')')) + if (isRequest) "Ljava/lang/String;" else ""
            val returned = Type.getReturnType(descriptor)
            val common = returned.internalNameOrNull()?.let { CRONET_CLASSES[it.removePrefix(CRONET)] }
            val result = common?.let { "L$CRONET$it;" } ?: returned.descriptor
            super.visitMethodInsn(Opcodes.INVOKESTATIC, CRONET_HOOKS, name, "(L$CRONET$receiver;$arguments)$result", false)
            if (result != returned.descriptor) visitTypeInsn(Opcodes.CHECKCAST, returned.internalName)
        }

        private fun hook(name: String, descriptor: String) =
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, name, descriptor, false)

        private fun site() = visitLdcInsn("$owner\t${readableName(className, method)}(${file ?: "Unknown"}:$line)")
    }
}

private fun Type.internalNameOrNull() = if (sort == Type.OBJECT) internalName else null

private fun readableName(className: String, method: String): String {
    val packageName = className.substringBeforeLast('.', "")
    val parts = className.substringAfterLast('.').split('$')
        .filterNot { it.isEmpty() || it.all(Char::isDigit) || it.startsWith("lambda") || it in GENERATED }
    val function = method.substringBefore('$').substringBefore('-').removeSuffix("_delegate")
        .takeUnless { it.isEmpty() || it.startsWith("<") || it.startsWith("_get_lambda") || it == "invoke" || it == "invokeSuspend" }
    return (listOf(packageName) + parts + listOfNotNull(function)).filter { it.isNotEmpty() }.joinToString(".")
}
