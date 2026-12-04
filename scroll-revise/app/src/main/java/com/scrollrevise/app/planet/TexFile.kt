package com.scrollrevise.app.planet

import com.google.android.filament.Engine
import com.google.android.filament.Texture
import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A compressed texture made by tools/models/pack_textures.py: ETC2 blocks for every mip level, which the phone's GPU
 * reads directly (a 4096 texture takes 8 MB there instead of 64).
 *
 * File: "TEX1", then little-endian u32 width, height, levels, format (1 sRGB colour, 2 linear), then each level as a u32
 * byte count and its blocks.
 */
class TexFile(val width: Int, val height: Int, val format: Int, val levels: List<ByteArray>) {
    fun upload(engine: Engine, srgb: Boolean): Texture {
        val internal = if (srgb) Texture.InternalFormat.ETC2_SRGB8 else Texture.InternalFormat.ETC2_RGB8
        val compressed = if (srgb) Texture.CompressedFormat.ETC2_SRGB8 else Texture.CompressedFormat.ETC2_RGB8
        val tex = Texture.Builder().width(width).height(height).levels(levels.size)
            .sampler(Texture.Sampler.SAMPLER_2D).format(internal).build(engine)
        for ((i, data) in levels.withIndex()) {
            val buf = ByteBuffer.allocateDirect(data.size).order(ByteOrder.nativeOrder()).put(data)
            buf.flip()
            tex.setImage(engine, i, Texture.PixelBufferDescriptor(buf, compressed, data.size))
        }
        return tex
    }

    companion object {
        fun read(input: InputStream): TexFile = input.use { raw ->
            val s = DataInputStream(raw.buffered(1 shl 16))
            val magic = ByteArray(4).also { s.readFully(it) }
            check(String(magic) == "TEX1") { "not a texture file" }
            fun u32(): Int = Integer.reverseBytes(s.readInt())
            val w = u32()
            val h = u32()
            val n = u32()
            val fmt = u32()
            val levels = ArrayList<ByteArray>(n)
            repeat(n) { levels += ByteArray(u32()).also { s.readFully(it) } }
            TexFile(w, h, fmt, levels)
        }

        /** Can this phone's GPU read ETC2 directly? (Every OpenGL ES 3 and Vulkan phone should.) */
        fun supported(engine: Engine) = Texture.isTextureFormatSupported(engine, Texture.InternalFormat.ETC2_SRGB8) &&
            Texture.isTextureFormatSupported(engine, Texture.InternalFormat.ETC2_RGB8)
    }
}
