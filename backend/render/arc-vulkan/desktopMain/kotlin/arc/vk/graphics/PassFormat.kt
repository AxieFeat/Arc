package arc.vk.graphics

/**
 * All targets with the same attachments share their render pass and graphics pipelines.
 */
internal data class PassFormat(val depth: Boolean, val hdr: Boolean, val colors: Int, val samples: Int) {

    val count = if (depth) colors + 1 else colors
    val multisampled = samples > 1

    companion object {

        val SCREEN = PassFormat(depth = true, hdr = false, colors = 1, samples = 1)
    }
}
