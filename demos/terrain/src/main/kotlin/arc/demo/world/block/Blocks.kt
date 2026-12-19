package arc.demo.world.block

import arc.model.texture.ModelTexture
import arc.texture.TextureAtlas

object Blocks {

    // The sample uses a single tile until the world provides an atlas.
    val texture: ModelTexture = ModelTexture.builder()
        .setImage(
            "iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAAAAAA6mKC9AAAAZElEQVR42jWNsQ0AMQjEGJcB3HsEr/xSkncBOgkfUyXIguoo" +
            "4mEXGdkFFvBdlGmpwKCAWIWOeYFladCK4n2BXZZn6vR3dsXRfLnKWfFoXmtUrX81AiboaZ9u4I1G8KdqPICl6AdyLn2NfcJF" +
            "IAAAAABJRU5ErkJggg=="
        )
        .build()

    val blocksAtlas: TextureAtlas by lazy { texture.toAtlasTexture() }
}
