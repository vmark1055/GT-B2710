package player;

/**
 * String concatenation without java.lang.StringBuilder.
 * CLDC 1.1 has no StringBuilder, so javac's implicit "a" + b would
 * produce a reference the phone cannot load.
 */
final class S {

    private S() {
    }

    static String s(String a, String b) {
        return new StringBuffer().append(a).append(b).toString();
    }

    static String s(String a, int b) {
        return new StringBuffer().append(a).append(b).toString();
    }

    static String s(String a, long b) {
        return new StringBuffer().append(a).append(b).toString();
    }

    static String s(String a, char b) {
        return new StringBuffer().append(a).append(b).toString();
    }

    static String s(String a, boolean b) {
        return new StringBuffer().append(a).append(b).toString();
    }
}
