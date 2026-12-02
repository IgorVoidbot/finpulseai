package com.finpulse.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.Charset;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/*
 * Bordas cobertas: ';' + vírgula decimal; ',' + ponto decimal; TAB; coluna D/C; inversão de sinal (fatura);
 * aspas com delimitador e aspas duplicadas; linhas de SALDO ignoradas; valor zero ignorado; linhas em branco;
 * Latin-1; cabeçalho sem colunas obrigatórias; data/valor inválidos com número da linha; limite de linhas.
 */
class CsvStatementParserTest {

    private final CsvStatementParser parser = new CsvStatementParser(100);

    @Test
    void parsesBrazilianBankStatement() {
        String csv = """
                Data;Descrição;Valor (R$)
                01/03/2026;SALDO ANTERIOR;1.000,00
                02/03/2026;PIX*PADARIA SAO JOAO;-12,50
                03/03/2026;"SUPERMERCADO BOM PRECO; LOJA 2";-1.234,56
                05/03/2026;PAGTO SALARIO;4.500,00
                05/03/2026;ESTORNO ZERADO;0,00

                """;
        ParsedStatement st = parser.parse(csv, false);

        assertThat(st.transactions()).hasSize(3);
        var first = st.transactions().getFirst();
        assertThat(first.date()).isEqualTo(LocalDate.of(2026, 3, 2));
        assertThat(first.amount()).isEqualByComparingTo("-12.50");
        assertThat(first.description()).isEqualTo("PIX*PADARIA SAO JOAO");
        assertThat(first.lineNumber()).isEqualTo(3);
        assertThat(st.transactions().get(1).description()).isEqualTo("SUPERMERCADO BOM PRECO; LOJA 2");
        assertThat(st.transactions().get(1).amount()).isEqualByComparingTo("-1234.56");
        assertThat(st.transactions().get(2).amount()).isEqualByComparingTo("4500.00");
        assertThat(st.ledgerBalance()).isNull();
    }

    @Test
    void parsesCommaDelimitedCardInvoiceWithPositiveExpenses() {
        // Formato comum de exportação de fatura: date,title,amount com compras positivas.
        String csv = """
                date,title,amount
                2026-03-10,Uber *Trip,23.90
                2026-03-11,"Restaurante \"\"Do Zé\"\"",45.00
                2026-03-12,Pagamento recebido,-500.00
                """;
        ParsedStatement st = parser.parse(csv, true);

        assertThat(st.transactions()).extracting(l -> l.amount().toPlainString())
                .containsExactly("-23.90", "-45.00", "500.00");
        assertThat(st.transactions().get(1).description()).isEqualTo("Restaurante \"Do Zé\"");
    }

    @Test
    void appliesDebitCreditColumnRegardlessOfSign() {
        String csv = "Data\tHistórico\tValor\tD/C\n"
                + "01/02/2026\tCONTA DE LUZ\t150,00\tD\n"
                + "02/02/2026\tTED RECEBIDA\t-80,00\tC\n";
        ParsedStatement st = parser.parse(csv, true);

        assertThat(st.transactions()).extracting(l -> l.amount().toPlainString())
                .containsExactly("-150.00", "80.00");
    }

    @Test
    void acceptsTwoDigitYearAndDashedDates() {
        String csv = "Data;Descricao;Valor\n31/12/25;A;-1,00\n01-01-2026;B;-2,00\n";
        ParsedStatement st = parser.parse(csv, false);
        assertThat(st.transactions()).extracting(ParsedStatement.Line::date)
                .containsExactly(LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 1));
    }

    @Test
    void decodesLatin1AccentedFile() {
        byte[] latin1 = "Data;Descrição;Valor\n02/03/2026;AÇOUGUE SÃO JOSÉ;-30,00\n"
                .getBytes(Charset.forName("ISO-8859-1"));
        ParsedStatement st = parser.parse(TextDecoder.decode(latin1), false);
        assertThat(st.transactions().getFirst().description()).isEqualTo("AÇOUGUE SÃO JOSÉ");
    }

    @Test
    void rejectsHeaderWithoutRequiredColumns() {
        assertThatThrownBy(() -> parser.parse("Quando;Onde\n01/01/2026;X\n", false))
                .isInstanceOf(StatementParseException.class)
                .hasMessageContaining("data")
                .hasMessageContaining("valor")
                .satisfies(e -> assertThat(((StatementParseException) e).lineNumber()).isEqualTo(1));
    }

    @Test
    void reportsLineNumberOfInvalidDate() {
        String csv = "Data;Descricao;Valor\n01/01/2026;OK;-1,00\n31/02/2026;DATA IMPOSSIVEL;-1,00\n";
        assertThatThrownBy(() -> parser.parse(csv, false))
                .isInstanceOf(StatementParseException.class)
                .hasMessageContaining("31/02/2026")
                .satisfies(e -> assertThat(((StatementParseException) e).lineNumber()).isEqualTo(3));
    }

    @Test
    void reportsLineNumberOfInvalidAmount() {
        String csv = "Data;Descricao;Valor\n01/01/2026;X;abc\n";
        assertThatThrownBy(() -> parser.parse(csv, false))
                .isInstanceOf(StatementParseException.class)
                .satisfies(e -> assertThat(((StatementParseException) e).lineNumber()).isEqualTo(2));
    }

    @Test
    void rejectsRowWithMissingColumnsAndUnclosedQuotes() {
        assertThatThrownBy(() -> parser.parse("Data;Descricao;Valor\n01/01/2026;X\n", false))
                .isInstanceOf(StatementParseException.class).hasMessageContaining("menos colunas");
        assertThatThrownBy(() -> parser.parse("Data;Descricao;Valor\n01/01/2026;\"X;-1,00\n", false))
                .isInstanceOf(StatementParseException.class).hasMessageContaining("Aspas");
    }

    @Test
    void rejectsEmptyFileAndTooManyRows() {
        assertThatThrownBy(() -> parser.parse("\n\n", false)).isInstanceOf(StatementParseException.class);

        StringBuilder big = new StringBuilder("Data;Descricao;Valor\n");
        for (int i = 0; i < 101; i++) {
            big.append("01/01/2026;X").append(i).append(";-1,00\n");
        }
        assertThatThrownBy(() -> parser.parse(big.toString(), false))
                .isInstanceOf(StatementParseException.class).hasMessageContaining("limite");
    }
}
