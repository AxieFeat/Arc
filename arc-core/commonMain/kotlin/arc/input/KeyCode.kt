package arc.input

import kotlin.jvm.JvmStatic

/**
 * Stable physical identifiers remain unchanged when the keyboard layout changes.
 */
@Suppress("UndocumentedPublicProperty") // The enum entries share the mapping described by the type.
enum class KeyCode(
    /**
     * Input device family.
     */
    val keyType: KeyType,
    /**
     * Stable identifier persisted in bindings.
     */
    val id: Int,
    private val legacyId: Int,
    /**
     * Conventional character for saved binding labels.
     */
    val char: Char? = null,
) {

    ANY(KeyType.UNKNOWN, 3001, -1),
    ANY_KEY(KeyType.KEY, 3002, -1),
    ANY_MOUSE(KeyType.MOUSE, 3003, -1),

    MOUSE_LEFT(KeyType.MOUSE, 2001, 0),
    MOUSE_RIGHT(KeyType.MOUSE, 2002, 1),
    MOUSE_MIDDLE(KeyType.MOUSE, 2003, 2),
    MOUSE_BACK(KeyType.MOUSE, 2004, 3),
    MOUSE_FORWARD(KeyType.MOUSE, 2005, 4),
    MOUSE_SCROLL(KeyType.MOUSE, 3004, -1),

    KEY_ESCAPE(KeyType.KEY, 1001, 256),
    KEY_LMETA(KeyType.KEY, 1002, 343),
    KEY_RMETA(KeyType.KEY, 1003, 347),
    KEY_LCONTROL(KeyType.KEY, 1004, 341),
    KEY_RCONTROL(KeyType.KEY, 1005, 345),
    KEY_LSHIFT(KeyType.KEY, 1006, 340),
    KEY_RSHIFT(KeyType.KEY, 1007, 344),
    KEY_LMENU(KeyType.KEY, 1008, 342),
    KEY_RMENU(KeyType.KEY, 1009, 346),
    KEY_MENU(KeyType.KEY, 1010, 348),
    KEY_MINUS(KeyType.KEY, 1011, 45, '-'),
    KEY_EQUALS(KeyType.KEY, 1012, 61, '='),
    KEY_BACKSPACE(KeyType.KEY, 1013, 259),
    KEY_ENTER(KeyType.KEY, 1014, 257),
    KEY_TAB(KeyType.KEY, 1015, 258),
    KEY_LBRACKET(KeyType.KEY, 1016, 91, '['),
    KEY_RBRACKET(KeyType.KEY, 1017, 93, ']'),
    KEY_SEMICOLON(KeyType.KEY, 1018, 59, ';'),
    KEY_APOSTROPHE(KeyType.KEY, 1019, 39, '\''),
    KEY_GRAVE(KeyType.KEY, 1020, 96, '`'),
    KEY_BACKSLASH(KeyType.KEY, 1021, 92, '\\'),
    KEY_COMMA(KeyType.KEY, 1022, 44, ','),
    KEY_PERIOD(KeyType.KEY, 1023, 46, '.'),
    KEY_SLASH(KeyType.KEY, 1024, 47, '/'),
    KEY_MULTIPLY(KeyType.KEY, 1025, 332, '*'),
    KEY_SPACE(KeyType.KEY, 1026, 32, ' '),
    KEY_CAPITAL(KeyType.KEY, 1027, 280),
    KEY_LEFT(KeyType.KEY, 1028, 263),
    KEY_UP(KeyType.KEY, 1029, 265),
    KEY_RIGHT(KeyType.KEY, 1030, 262),
    KEY_DOWN(KeyType.KEY, 1031, 264),
    KEY_NUMLOCK(KeyType.KEY, 1032, 282),
    KEY_SCROLL(KeyType.KEY, 1033, 281),
    KEY_SUBTRACT(KeyType.KEY, 1034, 333, '-'),
    KEY_ADD(KeyType.KEY, 1035, 334, '+'),
    KEY_DIVIDE(KeyType.KEY, 1036, 331, '/'),
    KEY_DECIMAL(KeyType.KEY, 1037, 330, '.'),
    KEY_NUMPAD0(KeyType.KEY, 1038, 320, '0'),
    KEY_NUMPAD1(KeyType.KEY, 1039, 321, '1'),
    KEY_NUMPAD2(KeyType.KEY, 1040, 322, '2'),
    KEY_NUMPAD3(KeyType.KEY, 1041, 323, '3'),
    KEY_NUMPAD4(KeyType.KEY, 1042, 324, '4'),
    KEY_NUMPAD5(KeyType.KEY, 1043, 325, '5'),
    KEY_NUMPAD6(KeyType.KEY, 1044, 326, '6'),
    KEY_NUMPAD7(KeyType.KEY, 1045, 327, '7'),
    KEY_NUMPAD8(KeyType.KEY, 1046, 328, '8'),
    KEY_NUMPAD9(KeyType.KEY, 1047, 329, '9'),
    KEY_A(KeyType.KEY, 1048, 65, 'a'),
    KEY_B(KeyType.KEY, 1049, 66, 'b'),
    KEY_C(KeyType.KEY, 1050, 67, 'c'),
    KEY_D(KeyType.KEY, 1051, 68, 'd'),
    KEY_E(KeyType.KEY, 1052, 69, 'e'),
    KEY_F(KeyType.KEY, 1053, 70, 'f'),
    KEY_G(KeyType.KEY, 1054, 71, 'g'),
    KEY_H(KeyType.KEY, 1055, 72, 'h'),
    KEY_I(KeyType.KEY, 1056, 73, 'i'),
    KEY_J(KeyType.KEY, 1057, 74, 'j'),
    KEY_K(KeyType.KEY, 1058, 75, 'k'),
    KEY_L(KeyType.KEY, 1059, 76, 'l'),
    KEY_M(KeyType.KEY, 1060, 77, 'm'),
    KEY_N(KeyType.KEY, 1061, 78, 'n'),
    KEY_O(KeyType.KEY, 1062, 79, 'o'),
    KEY_P(KeyType.KEY, 1063, 80, 'p'),
    KEY_Q(KeyType.KEY, 1064, 81, 'q'),
    KEY_R(KeyType.KEY, 1065, 82, 'r'),
    KEY_S(KeyType.KEY, 1066, 83, 's'),
    KEY_T(KeyType.KEY, 1067, 84, 't'),
    KEY_U(KeyType.KEY, 1068, 85, 'u'),
    KEY_V(KeyType.KEY, 1069, 86, 'v'),
    KEY_W(KeyType.KEY, 1070, 87, 'w'),
    KEY_X(KeyType.KEY, 1071, 88, 'x'),
    KEY_Y(KeyType.KEY, 1072, 89, 'y'),
    KEY_Z(KeyType.KEY, 1073, 90, 'z'),
    KEY_0(KeyType.KEY, 1074, 48, '0'),
    KEY_1(KeyType.KEY, 1075, 49, '1'),
    KEY_2(KeyType.KEY, 1076, 50, '2'),
    KEY_3(KeyType.KEY, 1077, 51, '3'),
    KEY_4(KeyType.KEY, 1078, 52, '4'),
    KEY_5(KeyType.KEY, 1079, 53, '5'),
    KEY_6(KeyType.KEY, 1080, 54, '6'),
    KEY_7(KeyType.KEY, 1081, 55, '7'),
    KEY_8(KeyType.KEY, 1082, 56, '8'),
    KEY_9(KeyType.KEY, 1083, 57, '9'),
    KEY_F1(KeyType.KEY, 1084, 290),
    KEY_F2(KeyType.KEY, 1085, 291),
    KEY_F3(KeyType.KEY, 1086, 292),
    KEY_F4(KeyType.KEY, 1087, 293),
    KEY_F5(KeyType.KEY, 1088, 294),
    KEY_F6(KeyType.KEY, 1089, 295),
    KEY_F7(KeyType.KEY, 1090, 296),
    KEY_F8(KeyType.KEY, 1091, 297),
    KEY_F9(KeyType.KEY, 1092, 298),
    KEY_F10(KeyType.KEY, 1093, 299),
    KEY_F11(KeyType.KEY, 1094, 300),
    KEY_F12(KeyType.KEY, 1095, 301),
    KEY_F13(KeyType.KEY, 1096, 302),
    KEY_F14(KeyType.KEY, 1097, 303),
    KEY_F15(KeyType.KEY, 1098, 304),
    KEY_F16(KeyType.KEY, 1099, 305),
    KEY_F17(KeyType.KEY, 1100, 306),
    KEY_F18(KeyType.KEY, 1101, 307),
    KEY_F19(KeyType.KEY, 1102, 308),
    KEY_DELETE(KeyType.KEY, 1103, 261),
    KEY_HOME(KeyType.KEY, 1104, 268),
    KEY_END(KeyType.KEY, 1105, 269),
    KEY_INSERT(KeyType.KEY, 1106, 260),
    KEY_PAGE_UP(KeyType.KEY, 1107, 266),
    KEY_PAGE_DOWN(KeyType.KEY, 1108, 267),
    KEY_PRINT_SCREEN(KeyType.KEY, 1109, 283),
    KEY_PAUSE(KeyType.KEY, 1110, 284),
    KEY_NUMPAD_ENTER(KeyType.KEY, 1111, 335),
    KEY_NUMPAD_EQUAL(KeyType.KEY, 1112, 336),
    KEY_WORLD_1(KeyType.KEY, 1113, 161),
    KEY_WORLD_2(KeyType.KEY, 1114, 162),
    KEY_F20(KeyType.KEY, 1115, 309),
    KEY_F21(KeyType.KEY, 1116, 310),
    KEY_F22(KeyType.KEY, 1117, 311),
    KEY_F23(KeyType.KEY, 1118, 312),
    KEY_F24(KeyType.KEY, 1119, 313),
    KEY_F25(KeyType.KEY, 1120, 314),
    MOUSE_6(KeyType.MOUSE, 2006, 5),
    MOUSE_7(KeyType.MOUSE, 2007, 6),
    MOUSE_8(KeyType.MOUSE, 2008, 7),
    UNKNOWN(KeyType.UNKNOWN, 3005, -2);

    companion object {

        private val byId = entries.associateBy { it.id }
        private val legacy = entries.filter { it.legacyId >= 0 }.associateBy { it.legacyId }

        /**
         * Reads a saved binding. Old numeric IDs are accepted and can be saved again using [id].
         * Legacy -1 represented several wildcards and defaults to [ANY].
         *
         * @param id Identifier to resolve.
         *
         * @return Matching key code or the unknown key sentinel.
         */
        @JvmStatic
        fun fromId(id: Int): KeyCode = if (id == -1) ANY else byId[id] ?: legacy[id] ?: UNKNOWN

        /**
         * Decode only the stable IDs carried by window events. Unknown native values are never wildcards.
         *
         * @param id Identifier to resolve.
         *
         * @return Matching physical key code or the unknown key sentinel.
         */
        @JvmStatic
        fun fromPhysicalId(id: Int): KeyCode = byId[id]?.takeIf { it.legacyId >= 0 } ?: UNKNOWN

        /**
         * Returns all keys with this conventional character.
         *
         * @param char Character to look up.
         *
         * @return Keys associated with this character.
         */
        @JvmStatic
        fun fromChar(char: Char): List<KeyCode> = entries.filter { it.char == char }
    }
}
