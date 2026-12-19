package swisseph;

/**
 * @author Yura Krymlov
 * @version 2.10.04
 */
public final class SwissephTest {
    private static final String SWISSEPH_LIBRARY_NAME = "swe-2.10.04";
    private static final SwissephTest swissephTest = new SwissephTest();

    private SwissephTest() {
        System.loadLibrary(SWISSEPH_LIBRARY_NAME);
    }

    public static SwissephTest cli() {
        return swissephTest;
    }

    public StringBuilder help() {
        StringBuilder sout = new StringBuilder();
        swe_test_main("swetest -h", sout);
        return sout;
    }

    /**
     * One swetest run. All native calls of this class share global buffers, and the state of
     * the Swiss Ephemeris belongs to the thread: always call them from one and the same thread.
     *
     * @param args the options, one per element, without the program name
     * @return the exit code in the first byte, then the output in UTF-8
     */
    public static native byte[] run(String[] args);

    /** the older form: options separated by blanks, the first word may be the program name */
    public static native int swe_test_main(String args, StringBuilder sout);

    /** the obama.c example of the Swiss Ephemeris; args are not used */
    public static native int obama_test_main(String args, StringBuilder sout);
}
