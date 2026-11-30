package io.legado.app.help.pet

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import io.legado.pet.api.PetAssets
import io.legado.pet.api.PetPlugin
import io.legado.pet.api.PetSession
import splitties.init.appCtx
import java.io.Closeable
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal data class BuiltinPetSpec(
    val id: String,
    val name: String,
    val description: String,
    val assetPath: String,
    val sizeDp: Float = 76f,
)

/**
 * 内置 AI 桌宠注册表：
 * 无需外部 ZIP/DEX 插件，直接复用 PetPlugin / PetSession ABI 接入 AI 入口管理与主界面桌宠层。
 */
internal object BuiltinPetRegistry {

    val specs: List<BuiltinPetSpec> = listOf(
        BuiltinPetSpec(
            id = "builtin_book_cat",
            name = "墨团书猫",
            description = "戴圆框眼镜、怀抱星星书签小书的软萌伴读猫咪",
            assetPath = "builtin_pets/builtin_book_cat.png",
        ),
        BuiltinPetSpec(
            id = "builtin_star_owl",
            name = "星语猫头鹰",
            description = "戴学者贝雷帽、手提暖光小灯笼的深夜伴读智者",
            assetPath = "builtin_pets/builtin_star_owl.png",
        ),
        BuiltinPetSpec(
            id = "builtin_cyber_bot",
            name = "灵犀智核",
            description = "柔和珠光与青色星火光环的现代 AI 悬浮小助手",
            assetPath = "builtin_pets/builtin_cyber_bot.png",
        ),
        BuiltinPetSpec(
            id = "builtin_shiba_reader",
            name = "柴犬书童",
            description = "系着青色围巾、坐在精装书上的元气伴读柴犬",
            assetPath = "builtin_pets/builtin_shiba_reader.png",
        ),
    )

    private val specMap = specs.associateBy { it.id }

    fun isBuiltin(id: String): Boolean = id in specMap

    fun choices(): List<PetChoice> = specs.map { PetChoice(it.id, it.name) }

    fun records(): List<PetLocalRecord> = specs.map(::toRecord)

    fun record(id: String): PetLocalRecord? = specMap[id]?.let(::toRecord)

    fun readPreview(id: String): ByteArray? {
        val spec = specMap[id] ?: return null
        return runCatching {
            appCtx.assets.open(spec.assetPath).use { it.readBytes() }
        }.getOrNull()
    }

    fun load(id: String): PetPluginHandle? {
        val spec = specMap[id] ?: return null
        val plugin = BuiltinSpritePetPlugin(spec)
        return PetPluginHandle(
            id = spec.id,
            provider = plugin,
            file = null,
            sha256 = "builtin_${spec.id}",
            assetOpener = { BuiltinAssetLease(spec.assetPath) },
        )
    }

    private fun toRecord(spec: BuiltinPetSpec): PetLocalRecord {
        val manifest = PetPluginManifest(
            schemaVersion = 2,
            kind = "pet",
            apiVersion = 2,
            id = spec.id,
            name = spec.name,
            versionCode = 1,
            entryClass = BuiltinSpritePetPlugin::class.java.name,
        )
        val info = PetPackageInfo(
            schemaVersion = 1,
            versionName = "1.0",
            author = "内置",
            description = spec.description,
            license = "Built-in",
            preview = spec.assetPath,
        )
        val sizeBytes = runCatching {
            appCtx.assets.openFd(spec.assetPath).use { it.length }
        }.getOrDefault(0L)
        return PetLocalRecord(
            id = spec.id,
            manifest = manifest,
            info = info,
            sha256 = "builtin_${spec.id}",
            sizeBytes = sizeBytes,
            origin = PetInstallOrigin(channel = "builtin"),
            installedAt = null,
            status = PetLocalStatus.READY,
            error = null,
        )
    }
}

private class BuiltinAssetLease(private val defaultAssetPath: String) : PetAssetClosable {
    override fun open(path: String): InputStream {
        val resolved = path.ifBlank { defaultAssetPath }
        return appCtx.assets.open(resolved)
    }

    override fun close() = Unit
}

private class BuiltinSpritePetPlugin(private val spec: BuiltinPetSpec) : PetPlugin {
    override val id: String = spec.id

    override fun createSession(assets: PetAssets): PetSession {
        val bitmap = assets.open(spec.assetPath).use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: error("无法加载内置宠物图片: ${spec.assetPath}")
        return BuiltinSpritePetSession(spec, bitmap)
    }
}

private class BuiltinSpritePetSession(
    private val spec: BuiltinPetSpec,
    private var bitmap: Bitmap?,
) : PetSession {
    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x26000000
        style = Paint.Style.FILL
    }
    private val destRect = RectF()
    override val hitBounds = RectF()

    private var viewportW = 0f
    private var viewportH = 0f
    private var normX = 0.86f
    private var normY = 0.78f
    private var posX = 0f
    private var posY = 0f
    private var positioned = false
    private var visible = false

    private var elapsedMs = 0L
    private var pressing = false
    private var dragging = false
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f
    private var downX = 0f
    private var downY = 0f
    private var bounceVelocity = 0f
    private var bounceScale = 1f

    override fun resize(widthDp: Float, heightDp: Float) {
        viewportW = widthDp
        viewportH = heightDp
        if (widthDp <= 0f || heightDp <= 0f) return
        val half = spec.sizeDp / 2f
        val margin = 10f
        if (!positioned) {
            posX = (widthDp * normX).coerceIn(half + margin, (widthDp - half - margin).coerceAtLeast(half + margin))
            posY = (heightDp * normY).coerceIn(half + margin + 24f, (heightDp - half - 92f).coerceAtLeast(half + margin))
            positioned = true
        } else {
            clampPosition()
        }
        updateHitBounds()
    }

    override fun setVisible(visible: Boolean) {
        this.visible = visible
    }

    override fun draw(canvas: Canvas) {
        val bmp = bitmap ?: return
        if (!positioned || viewportW <= 0f || viewportH <= 0f) return

        val phase = (elapsedMs % 3200L).toFloat() / 3200f
        val bobY = if (dragging) 0f else sin(phase * 2.0 * PI).toFloat() * 3.6f
        val tiltDeg = if (dragging) 0f else cos(phase * 2.0 * PI).toFloat() * 2.2f
        val breatheScale = if (dragging) 1.06f else 1f + sin(phase * 2.0 * PI).toFloat() * 0.018f
        val pressScale = if (pressing && !dragging) 0.92f else 1f
        val scale = breatheScale * pressScale * bounceScale

        val half = spec.sizeDp / 2f
        val drawCy = posY + bobY

        // Soft floating ground shadow below the pet
        val shadowFactor = (1f - (bobY + 4f) / 24f).coerceIn(0.75f, 1.05f)
        val shadowW = half * 0.62f * shadowFactor
        val shadowH = 5.5f * shadowFactor
        val shadowCy = posY + half * 0.88f
        canvas.drawOval(
            posX - shadowW,
            shadowCy - shadowH,
            posX + shadowW,
            shadowCy + shadowH,
            shadowPaint,
        )

        val save = canvas.save()
        try {
            canvas.translate(posX, drawCy)
            canvas.rotate(tiltDeg)
            canvas.scale(scale, scale)
            destRect.set(-half, -half, half, half)
            canvas.drawBitmap(bmp, null, destRect, drawPaint)
        } finally {
            canvas.restoreToCount(save)
        }
        updateHitBounds(bobY)
    }

    override fun hitTest(x: Float, y: Float): Boolean {
        val dx = x - posX
        val dy = y - posY
        val radius = spec.sizeDp * 0.52f
        return dx * dx + dy * dy <= radius * radius
    }

    override fun press(x: Float, y: Float, eventTimeMs: Long) {
        pressing = true
        dragging = false
        downX = x
        downY = y
        dragOffsetX = posX - x
        dragOffsetY = posY - y
    }

    override fun move(x: Float, y: Float, eventTimeMs: Long, dragging: Boolean) {
        if (dragging || hypot(x - downX, y - downY) > 6f) {
            this.dragging = true
            posX = x + dragOffsetX
            posY = y + dragOffsetY
            clampPosition()
            updateNormalized()
            updateHitBounds()
        }
    }

    override fun release(x: Float, y: Float): Boolean {
        val wasDragging = dragging
        pressing = false
        dragging = false
        if (wasDragging) {
            bounceVelocity = 0.012f
            return false
        }
        bounceVelocity = 0.018f
        return hitTest(x, y)
    }

    override fun cancel() {
        pressing = false
        dragging = false
    }

    override fun advance(deltaMs: Long) {
        val dt = deltaMs.coerceIn(0L, 64L)
        elapsedMs += dt
        if (abs(bounceScale - 1f) > 0.001f || abs(bounceVelocity) > 0.0005f) {
            val springK = 0.00035f
            val damping = 0.86f
            val force = (1f - bounceScale) * springK * dt
            bounceVelocity = (bounceVelocity + force) * damping
            bounceScale = (bounceScale + bounceVelocity * dt).coerceIn(0.85f, 1.15f)
        } else {
            bounceScale = 1f
            bounceVelocity = 0f
        }
    }

    override fun nextFrameDelayMs(): Long? {
        return if (visible) 16L else null
    }

    override fun saveState(): ByteArray? {
        if (!positioned) return null
        return ByteBuffer.allocate(12)
            .putInt(1)
            .putFloat(normX)
            .putFloat(normY)
            .array()
    }

    override fun restoreState(state: ByteArray) {
        if (state.size < 12) return
        val buf = ByteBuffer.wrap(state)
        val version = buf.int
        if (version != 1) return
        val rx = buf.float
        val ry = buf.float
        if (rx in 0.02f..0.98f && ry in 0.02f..0.98f) {
            normX = rx
            normY = ry
            if (viewportW > 0f && viewportH > 0f) {
                posX = viewportW * normX
                posY = viewportH * normY
                clampPosition()
                positioned = true
                updateHitBounds()
            }
        }
    }

    override fun close() {
        bitmap?.recycle()
        bitmap = null
    }

    private fun clampPosition() {
        if (viewportW <= 0f || viewportH <= 0f) return
        val half = spec.sizeDp / 2f
        val margin = 8f
        posX = posX.coerceIn(half + margin, (viewportW - half - margin).coerceAtLeast(half + margin))
        posY = posY.coerceIn(half + margin, (viewportH - half - margin).coerceAtLeast(half + margin))
    }

    private fun updateNormalized() {
        if (viewportW > 0f && viewportH > 0f) {
            normX = (posX / viewportW).coerceIn(0.05f, 0.95f)
            normY = (posY / viewportH).coerceIn(0.05f, 0.95f)
        }
    }

    private fun updateHitBounds(bobY: Float = 0f) {
        val half = spec.sizeDp / 2f
        hitBounds.set(posX - half, posY + bobY - half, posX + half, posY + bobY + half)
    }
}
