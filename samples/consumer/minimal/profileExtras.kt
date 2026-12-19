package arc.samples

import arc.Application

internal fun verifyProfile(application: Application, frame: ControlFrame) {
    check(application.renderContext.capabilities.scopedPass && frame.seed == 0)
}
