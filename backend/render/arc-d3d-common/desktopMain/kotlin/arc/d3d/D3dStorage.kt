package arc.d3d

import arc.graphics.StorageImage

internal class D3dStorage(context: D3dContext, width: Int, height: Int) :
    D3dTexture(context, width, height, null, false), StorageImage
