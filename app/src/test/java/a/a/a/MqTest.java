package a.a.a;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MqTest {

    @Test
    public void keepsQualifiedProjectTypeFromMenuSocket() {
        assertEquals("sample.model.Animal",
                mq.getMenuTypeName("sample.model.Animal"));
        assertEquals("sample.model.Animal",
                mq.getMenuTypeName("sample.model.Animal.animal"));
        assertEquals("com.example.model.Outer$Inner",
                mq.getMenuTypeName("com.example.model.Outer$Inner.value"));
    }

    @Test
    public void preservesBuiltInMenuTypeMapping() {
        assertEquals("Map", mq.getMenuTypeName("varMap"));
        assertEquals("ListInt", mq.getMenuTypeName("listInt"));
    }
}
