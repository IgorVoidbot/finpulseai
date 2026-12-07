package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Bordas: referência e ajuste no mesmo dia, evento identificado ou pendente em extrato posterior,
 * moeda e identidade de origem, chave com e sem identificador, compras iguais na mesma data.
 * A fixture de leitura é a já versionada em OfxStatementParserTest.
 */
class StatementTemporalIntegrityTest {

    @Test
    void m01EarlierReferenceAndLaterAdjustmentCollapseToOneCivilDay() {
        var reference = OfxStatementParser.parseOfxDate("20260331120000[-3:BRT]", 1);
        var adjustment = LocalDate.of(2026, 3, 31).atTime(18, 0);
        assertThat(reference).isEqualTo(adjustment.toLocalDate());
    }

    @Test
    @Disabled("R-02: preservar a ordem intradiária de referências com hora na S7-03")
    void m01TimedReferencesRetainTheirOrder() {
        var noon = OfxStatementParser.parseOfxDate("20260331120000[-3:BRT]", 1);
        var evening = OfxStatementParser.parseOfxDate("20260331180000[-3:BRT]", 1);
        assertThat(noon).isBefore(evening);
    }

    @Test
    void m03LaterReferenceCarriesBalanceAndBothKnownEventIdentifiers() {
        var parsed = new OfxStatementParser(10).parse(OfxStatementParserTest.SGML_V1);
        assertThat(parsed.balanceAsOf()).isEqualTo(LocalDate.of(2026, 3, 31));
        assertThat(parsed.ledgerBalance()).isEqualByComparingTo("3210.75");
        assertThat(parsed.transactions()).extracting(ParsedStatement.Line::externalId)
                .containsExactly("202603020001", "202603050001");
    }

    @Test
    void m04LaterReferenceDoesNotEstablishMembershipOfAPendingEvent() {
        var parsed = new OfxStatementParser(10).parse(OfxStatementParserTest.SGML_V1);
        var pendingDate = LocalDate.of(2026, 3, 30);
        assertThat(parsed.balanceAsOf()).isAfter(pendingDate);
        assertThat(parsed.transactions()).extracting(ParsedStatement.Line::externalId)
                .doesNotContain("evento-pendente");
    }

    @Test
    void m08ParserExposesOneLedgerAndOneListWithoutStatementIdentityOrCurrency() {
        assertThat(ParsedStatement.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactlyInAnyOrder("transactions", "ledgerBalance", "balanceAsOf");
        assertThat(ParsedStatement.Line.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactlyInAnyOrder("date", "amount", "description", "externalId", "lineNumber");
    }

    @Test
    @Disabled("R-34: preservar a identidade de origem na leitura; habilitar na S7-03")
    void m08StatementsFromDistinctAccountsKeepDistinctOrigins() {
        // Cabeçalhos fictícios sem saldo ou movimentos. Compara só a informação entregue pelo parser.
        String header = """
                <OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS>
                <CURDEF>BRL</CURDEF><BANKACCTFROM>
                <BANKID>001</BANKID><ACCTID>%s</ACCTID><ACCTTYPE>CHECKING</ACCTTYPE>
                </BANKACCTFROM></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>
                """;
        var parser = new OfxStatementParser(10);
        assertThat(parser.parse(header.formatted("A"))).isNotEqualTo(parser.parse(header.formatted("B")));
    }

    @Test
    void m10ImportedKeysDistinguishSourcesEvenForMatchingEconomicDetails() {
        var date = LocalDate.of(2026, 3, 2);
        for (String description : List.of("pagamento", "estorno")) {
            var amount = new BigDecimal("2.00");
            var csv = new ParsedStatement.Line(date, amount, description, null, 1);
            var ofx = new ParsedStatement.Line(date, amount, description, "evento-1", 1);
            assertThat(DedupKeys.generate(List.of(csv))).as(description)
                    .isNotEqualTo(DedupKeys.generate(List.of(ofx)));
        }
    }

    @Test
    void m11SameDayPurchasesKeepDistinctOccurrenceKeysInsideOneList() {
        var date = LocalDate.of(2026, 3, 2);
        var amount = new BigDecimal("-2.50");
        var first = new ParsedStatement.Line(date, amount, "café", null, 4);
        var second = new ParsedStatement.Line(date, amount, "café", null, 5);
        assertThat(DedupKeys.generate(List.of(first, second))).hasSize(2).doesNotHaveDuplicates();
    }

    @Test
    void m11BaselineSchemaScopesUniquenessToAccountAndDedupKey() throws IOException {
        try (var schema = getClass().getResourceAsStream("/db/migration/V1__init_schema.sql")) {
            assertThat(schema).isNotNull();
            var ddl = new String(schema.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(ddl).containsPattern(
                    "(?is)CREATE TABLE transactions\\s*\\([^;]*CONSTRAINT uk_transactions_dedup"
                            + "\\s+UNIQUE\\s*\\(\\s*account_id\\s*,\\s*dedup_key\\s*\\)");
        }
    }
}
