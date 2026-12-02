package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class OfxStatementParserTest {

    private final OfxStatementParser parser = new OfxStatementParser(100);

    static final String SGML_V1 = """
            OFXHEADER:100
            DATA:OFXSGML
            VERSION:102
            ENCODING:USASCII
            CHARSET:1252

            <OFX>
            <BANKMSGSRSV1><STMTTRNRS><STMTRS>
            <CURDEF>BRL
            <BANKTRANLIST>
            <DTSTART>20260301
            <DTEND>20260331
            <STMTTRN>
            <TRNTYPE>DEBIT
            <DTPOSTED>20260302120000[-3:BRT]
            <TRNAMT>-12.50
            <FITID>202603020001
            <MEMO>COMPRA CARTAO PADARIA SAO JOAO
            </STMTTRN>
            <STMTTRN>
            <TRNTYPE>CREDIT
            <DTPOSTED>20260305
            <TRNAMT>4500,00
            <FITID>202603050001
            <NAME>EMPRESA X
            <MEMO>PAGTO SALARIO
            </STMTTRN>
            <STMTTRN>
            <TRNTYPE>DEBIT
            <DTPOSTED>20260306
            <TRNAMT>0.00
            <FITID>202603060001
            <MEMO>ZERADO
            </STMTTRN>
            </BANKTRANLIST>
            <LEDGERBAL>
            <BALAMT>3210.75
            <DTASOF>20260331
            </LEDGERBAL>
            </STMTRS></STMTTRNRS></BANKMSGSRSV1>
            </OFX>
            """;

    @Test
    void parsesSgmlStatementWithLedgerBalance() {
        ParsedStatement st = parser.parse(SGML_V1);

        assertThat(st.transactions()).hasSize(2);
        var debit = st.transactions().get(0);
        assertThat(debit.date()).isEqualTo(LocalDate.of(2026, 3, 2));
        assertThat(debit.amount()).isEqualByComparingTo("-12.50");
        assertThat(debit.externalId()).isEqualTo("202603020001");
        assertThat(debit.description()).isEqualTo("COMPRA CARTAO PADARIA SAO JOAO");

        var credit = st.transactions().get(1);
        assertThat(credit.amount()).isEqualByComparingTo("4500.00");
        assertThat(credit.description()).isEqualTo("EMPRESA X - PAGTO SALARIO");

        assertThat(st.ledgerBalance()).isEqualByComparingTo("3210.75");
        assertThat(st.balanceAsOf()).isEqualTo(LocalDate.of(2026, 3, 31));
    }

    @Test
    void parsesXmlV2CreditCardStatement() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <?OFX OFXHEADER="200" VERSION="220"?>
                <OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><BANKTRANLIST>
                <STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20260310</DTPOSTED><TRNAMT>-89.90</TRNAMT>
                <FITID>abc-1</FITID><NAME>IFOOD *RESTAURANTE &amp; BAR</NAME></STMTTRN>
                </BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>
                """;
        ParsedStatement st = parser.parse(xml);

        assertThat(st.transactions()).singleElement().satisfies(l -> {
            assertThat(l.amount()).isEqualByComparingTo("-89.90");
            assertThat(l.description()).isEqualTo("IFOOD *RESTAURANTE & BAR");
            assertThat(l.externalId()).isEqualTo("abc-1");
        });
        assertThat(st.ledgerBalance()).isNull();
    }

    @Test
    void rejectsNonOfxContent() {
        assertThatThrownBy(() -> parser.parse("Data;Descricao;Valor\n"))
                .isInstanceOf(StatementParseException.class).hasMessageContaining("OFX");
    }

    @Test
    void reportsInvalidDateWithLine() {
        String bad = "<OFX>\n<STMTTRN>\n<DTPOSTED>2026\n<TRNAMT>-1.00\n</STMTTRN>\n</OFX>";
        assertThatThrownBy(() -> parser.parse(bad))
                .isInstanceOf(StatementParseException.class)
                .satisfies(e -> assertThat(((StatementParseException) e).lineNumber()).isEqualTo(2));
    }
}
