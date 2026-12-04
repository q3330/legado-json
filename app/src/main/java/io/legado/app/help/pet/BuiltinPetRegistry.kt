package io.legado.app.help.pet

internal data class BuiltinPetSpec(
    val id: String,
    val name: String,
    val description: String,
    val assetPath: String,
    val sizeDp: Float = 76f,
)

/**
 * 内置 AI 桌宠注册表：
 * 应用默认仅保留悬浮按钮入口，不再内置桌宠立绘资源；其余桌宠由用户后续通过插件自行导入。
 */
internal object BuiltinPetRegistry {

    val specs: List<BuiltinPetSpec> = emptyList()

    fun isBuiltin(id: String): Boolean = false

    fun choices(): List<PetChoice> = emptyList()

    fun records(): List<PetLocalRecord> = emptyList()

    fun record(id: String): PetLocalRecord? = null

    fun readPreview(id: String): ByteArray? = null

    fun load(id: String): PetPluginHandle? = null
}
