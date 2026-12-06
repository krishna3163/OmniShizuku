package moe.shizuku.plugin.shizutools.audio.data

/**
 * @author legendsayantan
 */
data class AudioOutputBase(
    val p : String, var d : Int,
    val volume:Float
):AudioOutputKey(p,d)
