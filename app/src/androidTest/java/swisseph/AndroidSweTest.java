package swisseph;


import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;

/**
 * @author Yura Krymlov
 * @version 1.0, 2024-02
 */
@RunWith(AndroidJUnit4.class)
public class AndroidSweTest {

    @BeforeClass
    public static void setUp() {
        System.out.println("setUp()... EPHE files in: " + TestEphe.folder());
        System.loadLibrary("swe-2.10.04");
    }

    @Test
    public void swe_test_main() {
        File epheFolder = TestEphe.folder();

        StringBuilder sout = new StringBuilder();
        SwissephTest.swe_test_main("TEST -testaa97 -edir"
                + epheFolder.getAbsolutePath(), sout);

        System.out.println(sout);
    }

    @AfterClass
    public static void tearDown() {
        System.out.println("tearDown()...");
    }

}
