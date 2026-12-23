package arc.graphics

import arc.util.pattern.Cleanable

/**
 * Owned sampling state, independent of a borrowed texture's parameters.
 */
interface TextureSampler : Cleanable, ContextResource
