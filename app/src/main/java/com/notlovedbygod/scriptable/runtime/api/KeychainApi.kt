package com.notlovedbygod.scriptable.runtime.api

import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.util.string
import com.notlovedbygod.scriptable.util.toJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** keychain.*: секреты, зашифрованные ключом Android Keystore. Отсутствующий ключ → null. */
object KeychainApi : NativeModule {
    override fun install(registry: NativeRegistry, ctx: RunContext) {
        val keychain = ctx.app.keychain
        fun key(args: JsonArray): String =
            args.string(0).also { require(it.isNotBlank()) { "keychain: ключ не может быть пустым" } }

        registry.sync("keychain.get") { args -> keychain.get(key(args)).toJson() }
        registry.sync("keychain.set") { args ->
            keychain.set(key(args), args.string(1))
            JsonNull
        }
        registry.sync("keychain.remove") { args ->
            keychain.remove(key(args))
            JsonNull
        }
        registry.sync("keychain.has") { args -> JsonPrimitive(keychain.has(key(args))) }
    }
}
