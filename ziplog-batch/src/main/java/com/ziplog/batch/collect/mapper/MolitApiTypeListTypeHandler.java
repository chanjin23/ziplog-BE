package com.ziplog.batch.collect.mapper;

import com.ziplog.batch.collect.client.MolitApiType;
import java.sql.Array;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

/**
 * List&lt;MolitApiType&gt; ↔ PostgreSQL VARCHAR[] 코드 배열 (raw.collect_request.data_types). 매퍼에서 typeHandler 로 명시해 쓴다
 */
public class MolitApiTypeListTypeHandler extends BaseTypeHandler<List<MolitApiType>> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<MolitApiType> parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setArray(i, ps.getConnection().createArrayOf("varchar",
                parameter.stream().map(Enum::name).toArray()));
    }

    @Override
    public List<MolitApiType> getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return toList(rs.getArray(columnName));
    }

    @Override
    public List<MolitApiType> getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return toList(rs.getArray(columnIndex));
    }

    @Override
    public List<MolitApiType> getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return toList(cs.getArray(columnIndex));
    }

    private List<MolitApiType> toList(Array array) throws SQLException {
        if (array == null) {
            return null;
        }
        try {
            return Arrays.stream((String[]) array.getArray()).map(MolitApiType::valueOf).toList();
        } finally {
            array.free();
        }
    }
}
