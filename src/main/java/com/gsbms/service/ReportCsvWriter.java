package com.gsbms.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Builds RFC 4180-style CSV documents for report exports.
 *
 * <p>Two safeguards matter for a government-style report:</p>
 * <ul>
 *   <li>Values are quoted and embedded quotes are doubled, so commas and line
 *       breaks cannot break the column layout.</li>
 *   <li>Cells beginning with {@code = + - @} are prefixed with an apostrophe so
 *       that spreadsheet software does not execute them as formulas.</li>
 * </ul>
 */
@Component
public class ReportCsvWriter {

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    public byte[] write(List<String> headers, List<List<String>> rows) {
        StringBuilder builder = new StringBuilder();
        appendRow(builder, headers);
        for (List<String> row : rows) {
            appendRow(builder, row);
        }
        byte[] body = builder.toString().getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[UTF8_BOM.length + body.length];
        System.arraycopy(UTF8_BOM, 0, result, 0, UTF8_BOM.length);
        System.arraycopy(body, 0, result, UTF8_BOM.length, body.length);
        return result;
    }

    public static String text(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        return String.valueOf(value);
    }

    private static void appendRow(StringBuilder builder, List<String> cells) {
        for (int index = 0; index < cells.size(); index++) {
            if (index > 0) {
                builder.append(',');
            }
            builder.append(escape(cells.get(index)));
        }
        builder.append("\r\n");
    }

    private static String escape(String raw) {
        String value = raw == null ? "" : raw;
        if (!value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }
}
