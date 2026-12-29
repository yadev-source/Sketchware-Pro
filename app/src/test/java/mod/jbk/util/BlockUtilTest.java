package mod.jbk.util;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BlockUtilTest {

    @Test
    public void recognizesQualifiedProjectTypes() {
        assertTrue(BlockUtil.isQualifiedTypeName("sample.Animal"));
        assertTrue(BlockUtil.isQualifiedTypeName("sample.model.Animal$Inner"));
    }

    @Test
    public void extractsProjectTypeFromMoreBlockParameterSpec() {
        org.junit.Assert.assertEquals(
                "sample.model.Animal",
                BlockUtil.getQualifiedMenuType("sample.model.Animal.animal"));
        org.junit.Assert.assertEquals(
                "sample.model.Animal",
                BlockUtil.getQualifiedMenuType("sample.model.Animal"));
        org.junit.Assert.assertNull(
                BlockUtil.getQualifiedMenuType("varMap.map"));
        org.junit.Assert.assertNull(
                BlockUtil.getQualifiedMenuType("sample.Animal."));
    }

    @Test
    public void encodesQualifiedTypesSoNativeMenuSocketDoesNotTruncateAtDot() {
        org.junit.Assert.assertEquals(
                "com~example~test~Animal",
                BlockUtil.encodeQualifiedMenuType("com.example.test.Animal"));
        assertTrue(BlockUtil.isEncodedQualifiedMenuType("com~example~test~Animal"));
        org.junit.Assert.assertEquals(
                "com.example.test.Animal",
                BlockUtil.getQualifiedMenuType("com~example~test~Animal"));
    }

    @Test
    public void extractsEncodedProjectTypeWithoutTreatingItAsParameterSuffix() {
        org.junit.Assert.assertEquals(
                "com.example.test.Animal",
                BlockUtil.getQualifiedMenuType("com~example~test~Animal"));
    }

    @Test
    public void doesNotTreatBuiltinMenuNamesAsQualifiedProjectTypes() {
        assertFalse(BlockUtil.isQualifiedTypeName("varMap"));
        assertFalse(BlockUtil.isQualifiedTypeName("listStr"));
        assertFalse(BlockUtil.isQualifiedTypeName("sample..Animal"));
        assertFalse(BlockUtil.isQualifiedTypeName(".Animal"));
        assertFalse(BlockUtil.isQualifiedTypeName("sample."));
    }
}
