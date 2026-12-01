package com.company.vendordoc.bank.service;

import com.company.vendordoc.bank.entity.BankStatement;
import com.company.vendordoc.bank.entity.BankTransaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BankStatementServiceTest {

    @Test
    void extractsMultipleTransactionsFromStatementTextWithoutSampleData() {
        BankStatementService service = new BankStatementService(null, null, null, null, null, null);
        BankStatement statement = BankStatement.builder().build();
        String rawText = """
                Date,Reference,Description,Amount,Counterparty,InvoiceReference
                2025-05-12,TX-904,Northwind settlement USD,1250.75,Northwind Imports,INV-NORTH-904
                2025-05-14,PAY-77,Consulting service EUR,82.10,Acme Services,INV-ACME-77
                """;

        List<BankTransaction> transactions = service.parseTransactionsFromText(rawText, statement);

        assertEquals(2, transactions.size());
        assertEquals("TX-904", transactions.get(0).getReference());
        assertEquals(LocalDate.of(2025, 5, 12), transactions.get(0).getTransactionDate());
        assertEquals(new BigDecimal("1250.75"), transactions.get(0).getAmount());
        assertEquals("USD", transactions.get(0).getCurrency());
        assertEquals("Northwind Imports", transactions.get(0).getCounterparty());
        assertEquals("INV-NORTH-904", transactions.get(0).getInvoiceReference());
        assertEquals("PAY-77", transactions.get(1).getReference());
        assertEquals("EUR", transactions.get(1).getCurrency());
    }

    @Test
    void extracts15TransactionsFromUobAccountActivitiesText() {
        BankStatementService service = new BankStatementService(null, null, null, null, null, null);
        BankStatement statement = BankStatement.builder().build();
        String uobRawText = """
                HUOB
                Account Activities
                Company
                NATSTEEL HOLDINGS PTE LTD
                Account
                SGD 4513094722
                Statement Date
                From 22/03/2021 to 22/03/2021
                15 Record(s) (Note: This is a filtered table.)
                Description
                INWARD TRF - TT
                0016015221211
                1 IRI 03224226C01
                HUATIONG CONTRACTOR
                PTE LTD
                Misc Credit
                1050572185
                BIL:1CMlL256375
                1 CMIL255944
                Inward CR - GIRO
                SHANGHAI TUNNEL ENGI
                OTHR Other
                20
                I of 2
                Deposit(SGD)
                78,214.25
                151,098.34
                1 09,014.44
                Withdrawal(SGD)
                0.00
                0.00
                0.00
                Account Activities
                Description
                Inward CR - GIRO
                ED. ZUEBLIN AKTIENGE
                OTHR Other
                1050566322
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Cheque Deposit
                Deposit(SGD)
                24,195.12
                167,981.17
                247,907.92
                232,161.05
                193,945.87
                4,220.71
                19,215.94
                105,743.90
                1 ,595.24
                318,368.48
                872.21
                3,913,667.45
                Withdrawal(SGD)
                0.00
                """;

        List<BankTransaction> transactions = service.parseTransactionsFromText(uobRawText, statement);

        assertEquals(15, transactions.size());
        assertEquals("UOB", statement.getBankName());
        assertEquals("4513094722", statement.getAccountNumber());
        assertEquals("22/03/2021", statement.getStatementPeriod());

        // Check Transaction 3 (Matching Shanghai Tunnel)
        BankTransaction tx3 = transactions.get(2);
        assertEquals(LocalDate.of(2021, 3, 22), tx3.getTransactionDate());
        assertEquals("20", tx3.getReference());
        assertEquals(new BigDecimal("109014.44"), tx3.getCredit());
        assertEquals(new BigDecimal("109014.44"), tx3.getAmount());
        assertEquals("SHANGHAI TUNNEL ENGI", tx3.getCounterparty());
        assertEquals("SGD", tx3.getCurrency());
    }
}
