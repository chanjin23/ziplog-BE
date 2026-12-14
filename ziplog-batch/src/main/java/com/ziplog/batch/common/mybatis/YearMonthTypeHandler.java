package com.ziplog.batch.common.mybatis;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

/**
 * YearMonth ↔ VARCHAR(6) 'yyyyMM' (raw.collect_request.from_ym·to_ym). 매퍼에서 typeHandler 로 명시해 쓴다
 */
public class YearMonthTypeHandler extends BaseTypeHandler<YearMonth> {

    private static final DateTimeFormatter YYYYMM = DateTimeFormatter.ofPattern("yyyyMM");

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, YearMonth parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setString(i, parameter.format(YYYYMM));
    }

    @Override
    public YearMonth getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return parse(rs.getString(columnName));
    }

    @Override
    public YearMonth getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return parse(rs.getString(columnIndex));
    }

    @Override
    public YearMonth getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return parse(cs.getString(columnIndex));
    }

    private YearMonth parse(String value) {
        return value == null ? null : YearMonth.parse(value, YYYYMM);
    }
}
