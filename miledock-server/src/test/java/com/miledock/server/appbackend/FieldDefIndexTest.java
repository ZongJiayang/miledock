package com.miledock.server.appbackend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.miledock.module.appbackend.enums.DataFieldType;
import com.miledock.module.appbackend.enums.IndexValueType;
import com.miledock.module.appbackend.service.data.model.FieldDef;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

import java.math.BigDecimal;

/** 验证记录写入和历史记录重建索引时使用的数值转换。 */
class FieldDefIndexTest {

    /** 整数和小数共用数值索引列，索引值应与查询条件精确匹配。 */
    @ParameterizedTest
    @CsvSource({
            "INTEGER, 42",
            "INTEGER, -999999999999999999",
            "NUMBER, 999999999999999999.123456"
    })
    void preservesNumericIndexPrecision(DataFieldType fieldType, String number) {
        FieldDef field = new FieldDef("amount", fieldType, true, null, false, null,
                null, null, null, null, null);
        JsonNode input = JsonNodeFactory.instance.stringNode(number);
        JsonNode stored = field.toJson(field.toValue(input, "amount"));
        Object internal = field.toValue(stored, "amount");

        FieldDef.TypedValue index = FieldDef.indexValue(IndexValueType.NUMBER, internal);

        assertEquals(new BigDecimal(number), index.numVal());
        assertEquals(FieldDef.parseIndexValue(IndexValueType.NUMBER, input, "amount"), index);
    }
}
