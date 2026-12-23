package arc.graphics

/**
 * Primitive topology used to assemble vertices in drawing order.
 */
enum class DrawerMode {

    /**
     * Each pair of vertices forms a line.
     * */
    LINES,

    /**
     * Adjacent vertices form connected lines.
     * */
    LINE_STRIP,

    /**
     * Each group of three vertices forms a triangle.
     * */
    TRIANGLES,

    /**
     * Consecutive triangles share an edge and alternate winding.
     * */
    TRIANGLE_STRIP,

    /**
     * Each triangle shares the first vertex.
     * */
    TRIANGLE_FAN
}
