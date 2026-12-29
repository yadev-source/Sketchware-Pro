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
    public void doesNotTreatBuiltinMenuNamesAsQualifiedProjectTypes() {
        assertFalse(BlockUtil.isQualifiedTypeName("varMap"));
        assertFalse(BlockUtil.isQualifiedTypeName("listStr"));
        assertFalse(BlockUtil.isQualifiedTypeName("sample..Animal"));
        assertFalse(BlockUtil.isQualifiedTypeName(".Animal"));
        assertFalse(BlockUtil.isQualifiedTypeName("sample."));
    }
}
