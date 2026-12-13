package dev.miglasskit

/** 柔光材质从 HyperOS 4 开始提供，旧系统和其他手机即使有同名方法，效果也不对。 */
object MiGlassSupport {
    val available: Boolean by lazy { systemVersion() >= 4 && NativeGlass.missingMethods(MiGlassMaterial.Reference).isEmpty() }

    private fun systemVersion(): Int = try {
        val read = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
        (read.invoke(null, "ro.mi.os.version.code") as? String)?.toIntOrNull() ?: 0
    } catch (_: ReflectiveOperationException) {
        0
    } catch (_: LinkageError) {
        0
    }
}
