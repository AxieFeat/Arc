package arc.model

import arc.model.animation.Animation
import arc.model.animation.Animator
import arc.model.animation.Keyframe
import arc.model.animation.SimpleAnimation
import arc.model.animation.SimpleAnimator
import arc.model.animation.SimpleKeyframe
import arc.model.cube.Cube
import arc.model.cube.CubeFace
import arc.model.cube.SimpleCube
import arc.model.cube.SimpleCubeFace
import arc.model.group.ElementGroup
import arc.model.group.SimpleElementGroup
import arc.model.texture.ModelTexture
import arc.model.texture.SimpleModelTexture
import arc.util.provider.ObjectProvider
import arc.util.provider.register

/**
 * Registers the portable model builders with the supplied provider.
 */
object SimpleModelFactories {

    fun bootstrap(provider: ObjectProvider) {
        // Parts of model.
        provider.register<Model.Builder>({ SimpleModel.Builder() })
        provider.register<Cube.Builder>({ SimpleCube.Builder() })
        provider.register<CubeFace.Builder>({ SimpleCubeFace.Builder() })
        provider.register<ModelTexture.Builder>({ SimpleModelTexture.Builder() })
        provider.register<ElementGroup.Builder>({ SimpleElementGroup.Builder() })
        provider.register<Animation.Builder>({ SimpleAnimation.Builder() })
        provider.register<Animator.Builder>({ SimpleAnimator.Builder() })
        provider.register<Keyframe.Builder>({ SimpleKeyframe.Builder() })
    }
}
