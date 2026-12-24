package com.jobtrack.service;

import com.jobtrack.entity.JobApplication;
import com.jobtrack.entity.enums.ApplicationStatus;
import com.jobtrack.entity.enums.EmploymentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CsvExportServiceTest {

    private final CsvExportService csvExportService = new CsvExportService();

    @Test
    @DisplayName("Export starts with a UTF-8 BOM followed by the header row")
    void exportStartsWithBomAndHeader() {
        byte[] csv = csvExportService.generateApplicationsCsv(List.of());

        assertThat(csv[0]).isEqualTo((byte) 0xEF);
        assertThat(csv[1]).isEqualTo((byte) 0xBB);
        assertThat(csv[2]).isEqualTo((byte) 0xBF);
        String text = new String(csv, 3, csv.length - 3, StandardCharsets.UTF_8);
        assertThat(text).startsWith("Application ID,Company Name,Job Title,Status");
        assertThat(text.lines()).hasSize(1);
    }

    @Test
    @DisplayName("Each application becomes one row with its fields in header order")
    void exportWritesOneRowPerApplication() {
        JobApplication app = new JobApplication();
        app.setId(7L);
        app.setCompanyName("Acme, Inc.");
        app.setJobTitle("Backend \"Java\" Engineer");
        app.setStatus(ApplicationStatus.APPLIED);
        app.setEmploymentType(EmploymentType.FULL_TIME);
        app.setLocation("Pune");
        app.setMinSalary(new BigDecimal("1000"));
        app.setMaxSalary(new BigDecimal("2000"));
        app.setSalaryCurrency("INR");
        app.setAppliedDate(LocalDate.of(2026, 12, 1));

        String text = new String(csvExportService.generateApplicationsCsv(List.of(app)), StandardCharsets.UTF_8);
        String row = text.lines().skip(1).findFirst().orElseThrow();

        assertThat(row).startsWith("7,\"Acme, Inc.\",\"Backend \"\"Java\"\" Engineer\",APPLIED,FULL_TIME,Pune,1000,2000,INR,2026-12-01,");
    }

    @Test
    @DisplayName("Plain values are written unchanged and null or empty values as empty cells")
    void escapeLeavesPlainValuesAlone() {
        assertThat(CsvExportService.escapeCsv("Acme")).isEqualTo("Acme");
        assertThat(CsvExportService.escapeCsv(null)).isEmpty();
        assertThat(CsvExportService.escapeCsv("")).isEmpty();
    }

    @Test
    @DisplayName("Values that look like spreadsheet formulas are neutralised")
    void escapeNeutralisesFormulaInjection() {
        assertThat(CsvExportService.escapeCsv("=HYPERLINK(\"http://evil\")"))
                .isEqualTo("\"'=HYPERLINK(\"\"http://evil\"\")\"");
        assertThat(CsvExportService.escapeCsv("+1234")).isEqualTo("'+1234");
        assertThat(CsvExportService.escapeCsv("-2+3")).isEqualTo("'-2+3");
        assertThat(CsvExportService.escapeCsv("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        assertThat(CsvExportService.escapeCsv("\tcmd")).isEqualTo("'\tcmd");
    }

    @Test
    @DisplayName("Values with commas, quotes or line breaks are quoted per RFC 4180")
    void escapeQuotesSpecialCharacters() {
        assertThat(CsvExportService.escapeCsv("a,b")).isEqualTo("\"a,b\"");
        assertThat(CsvExportService.escapeCsv("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(CsvExportService.escapeCsv("line1\nline2")).isEqualTo("\"line1\nline2\"");
    }
}
