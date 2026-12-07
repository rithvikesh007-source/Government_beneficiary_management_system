package com.gsbms.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the CSV writer used by every report export. These checks pin
 * the BOM, CRLF rows, quoting and spreadsheet formula neutralisation because a
 * regression here silently corrupts a downloaded government-style report.
 */
class ReportCsvWriterTest {

    private final ReportCsvWriter writer = new ReportCsvWriter();

    @Test
    @DisplayName("Output starts with a UTF-8 BOM and uses CRLF row endings")
    void writesBomAndCrLfRows() {
        byte[] csv = writer.write(List.of("Code", "Name"),
                List.of(List.of("BEN-1", "Asha"), List.of("BEN-2", "Ravi")));

        assertThat(csv).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        String text = new String(csv, StandardCharsets.UTF_8);
        assertThat(text).isEqualTo("\uFEFFCode,Name\r\nBEN-1,Asha\r\nBEN-2,Ravi\r\n");
    }

    @Test
    @DisplayName("A header-only document is valid")
    void writesHeaderOnly() {
        String text = new String(writer.write(List.of("A", "B"), List.of()),
                StandardCharsets.UTF_8);
        assertThat(text).isEqualTo("\uFEFFA,B\r\n");
    }

    @Test
    @DisplayName("Commas, quotes and line breaks are quoted per RFC 4180")
    void quotesSpecialCharacters() {
        String text = new String(writer.write(List.of("Value"),
                List.of(List.of("a,b"), List.of("say \"hi\""), List.of("line\nbreak"),
                        List.of("carriage\rreturn"))), StandardCharsets.UTF_8);

        assertThat(text).contains("\"a,b\"");
        assertThat(text).contains("\"say \"\"hi\"\"\"");
        assertThat(text).contains("\"line\nbreak\"");
        assertThat(text).contains("\"carriage\rreturn\"");
    }

    @Test
    @DisplayName("Cells beginning with a formula character are prefixed with an apostrophe")
    void neutralisesFormulaInjection() {
        String text = new String(writer.write(List.of("A", "B", "C", "D", "E"),
                List.of(List.of("=1+1", "+SUM(A1)", "-2", "@cmd", "safe"))),
                StandardCharsets.UTF_8);

        assertThat(text).contains("\r\n'=1+1,'+SUM(A1),'-2,'@cmd,safe\r\n");
    }

    @Test
    @DisplayName("Formula neutralisation happens before quoting")
    void neutralisesAndQuotesTogether() {
        String text = new String(writer.write(List.of("A"),
                List.of(List.of("=SUM(1,2), \"x\""))), StandardCharsets.UTF_8);
        assertThat(text).contains("\"'=SUM(1,2), \"\"x\"\"\"");
    }

    @Test
    @DisplayName("Empty and null cells are written as empty fields")
    void handlesEmptyAndNullCells() {
        String text = new String(writer.write(List.of("", "B"),
                List.of(java.util.Arrays.asList("", null))), StandardCharsets.UTF_8);
        assertThat(text).isEqualTo("\uFEFF,B\r\n,\r\n");
    }

    @Test
    @DisplayName("Value text keeps BigDecimal precision and renders null as empty")
    void rendersValues() {
        assertThat(ReportCsvWriter.text(null)).isEmpty();
        assertThat(ReportCsvWriter.text(new BigDecimal("2500.00"))).isEqualTo("2500.00");
        assertThat(ReportCsvWriter.text(new BigDecimal("1E+3"))).isEqualTo("1000");
        assertThat(ReportCsvWriter.text(42)).isEqualTo("42");
        assertThat(ReportCsvWriter.text(" text ")).isEqualTo(" text ");
    }
}
