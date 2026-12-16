package com.example

import com.example.data.local.dao.BillWithDetails
import com.example.data.local.entity.CreditCardBillEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.domain.logic.MessageClassification
import com.example.domain.logic.ParsedMessageType
import com.example.domain.logic.PaymentCoverage
import com.example.domain.logic.StatementTextParser
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementTextParserTest {

    private val savedCards = listOf(
        CreditCardEntity(1L, "HDFC Bank", "Regalia Gold", "4821", 300000.0, 0),
        CreditCardEntity(2L, "SBI Card", "SimplyCLICK", "9034", 150000.0, 1),
        CreditCardEntity(3L, "ICICI Bank", "Amazon Pay ICICI", "6172", 220000.0, 2)
    )

    @Test
    fun `parses hdfc statement sms and matches saved card`() {
        val sms = "HDFC Bank Credit Card xx4821 Statement generated. Total Amount Due: Rs. 28,500.00, Min Due: Rs. 1,425.00. Due Date: 20-Jan-2027."
        val parsed = StatementTextParser.parse(sms, savedCards)

        assertNotNull(parsed)
        assertEquals(ParsedMessageType.BILL_STATEMENT, parsed!!.messageType)
        assertEquals(MessageClassification.BILL_STATEMENT, parsed.classification)
        assertEquals(1L, parsed.matchedCardId)
        assertEquals("4821", parsed.lastFourDigits)
        assertEquals(28500.0, parsed.amount!!, 0.01)
        assertEquals(1425.0, parsed.minimumDue!!, 0.01)
        assertEquals("2027-01", parsed.billingMonth)
    }

    @Test
    fun `parses sbi email bill alert with INR and slash date`() {
        val email = "Your SBI Card ending 9034 bill is ready. Statement Amount: INR 18,450.50, Minimum Amount Due: INR 950. Pay by 22/12/2026 to avoid late fees."
        val parsed = StatementTextParser.parse(email, savedCards)

        assertNotNull(parsed)
        assertEquals(ParsedMessageType.BILL_STATEMENT, parsed!!.messageType)
        assertEquals(2L, parsed.matchedCardId)
        assertEquals(18450.50, parsed.amount!!, 0.01)
        assertEquals(950.0, parsed.minimumDue!!, 0.01)
        assertEquals("2026-12", parsed.billingMonth)
    }

    @Test
    fun `parses payment confirmation sms with payment app and utr`() {
        val sms = "Thank you for your payment of Rs.10,000 received towards ICICI Bank Card xx6172 via PhonePe Ref: UTR7788991122."
        val parsed = StatementTextParser.parse(sms, savedCards)

        assertNotNull(parsed)
        assertEquals(ParsedMessageType.PAYMENT_CONFIRMATION, parsed!!.messageType)
        assertEquals(MessageClassification.PAYMENT_BANK_CONFIRMED, parsed.classification)
        assertEquals(3L, parsed.matchedCardId)
        assertEquals(10000.0, parsed.amount!!, 0.01)
        assertEquals(PaymentApp.PHONEPE, parsed.detectedPaymentApp)
        assertEquals("UTR7788991122", parsed.transactionRef)
    }

    @Test
    fun `ignores unrelated non-financial notification text`() {
        val otpOrChat = "Hey, are we still meeting at 6pm today?"
        assertNull(StatementTextParser.parse(otpOrChat, savedCards))
    }

    @Test
    fun `strictly classifies HDFC Bank savings account debit as IGNORED_BANK_ACCOUNT_DEBIT not bill statement`() {
        val hdfcSentSms = "Sent Rs.5000.00 From HDFC Bank A/C *9876 To CRED On 16/12/26 Ref 412345678901"
        val res1 = StatementTextParser.classify(hdfcSentSms, savedCards)
        assertEquals(MessageClassification.IGNORED_BANK_ACCOUNT_DEBIT, res1.classification)
        assertNull(res1.parsed)

        val hdfcDebitedSms = "HDFC Bank: Rs 12,500.00 debited from A/c XX9876 on 16-12-26 via UPI to icicicc@axisb. Avl Bal Rs 42,100."
        val res2 = StatementTextParser.classify(hdfcDebitedSms, savedCards)
        assertEquals(MessageClassification.IGNORED_BANK_ACCOUNT_DEBIT, res2.classification)
        assertNull(res2.parsed)
    }

    @Test
    fun `strictly classifies savings account credit and salary alerts as IGNORED_BANK_ACCOUNT_CREDIT`() {
        val creditSms = "HDFC Bank: Rs. 45,000.00 credited to your A/c XX9876 via NEFT Salary on 16-12-26."
        val res = StatementTextParser.classify(creditSms, savedCards)
        assertEquals(MessageClassification.IGNORED_BANK_ACCOUNT_CREDIT, res.classification)
        assertNull(res.parsed)
    }

    @Test
    fun `strictly classifies credit card retail spend as IGNORED_CARD_SPEND`() {
        val spendSms = "Alert: Spent Rs. 1,450.00 on HDFC Bank Credit Card x4821 at SWIGGY on 16-12-26. Avl Lmt Rs. 2,85,000."
        val res = StatementTextParser.classify(spendSms, savedCards)
        assertEquals(MessageClassification.IGNORED_CARD_SPEND, res.classification)
        assertNull(res.parsed)
    }

    @Test
    fun `never falls back to another card of the same bank when 4-digit suffix is unrecognized`() {
        val unknownHdfcCardBill = "HDFC Bank Credit Card xx9999 Statement generated. Total Amount Due: Rs. 14,200.00, Min Due: Rs. 710.00. Due Date: 20-Jan-2027."
        val classified = StatementTextParser.classify(unknownHdfcCardBill, savedCards)
        assertEquals(MessageClassification.BILL_STATEMENT, classified.classification)
        assertNotNull(classified.parsed)
        assertNull("Unrecognized suffix 9999 must never match saved HDFC card 4821", classified.parsed!!.matchedCardId)
    }

    @Test
    fun `parses newly supported issuer statements such as AU Bank and Federal Bank`() {
        val auCard = CreditCardEntity(4L, "AU Small Finance Bank", "AU LIT", "3104", 180000.0, 2)
        val sms = "AU Small Finance Bank Credit Card xx3104 Statement generated. Total Amount Due: Rs. 9,420.00, Min Due: Rs. 471.00. Due Date: 18-Jan-2027."
        val parsed = StatementTextParser.parse(sms, savedCards + auCard)

        assertNotNull(parsed)
        assertEquals(ParsedMessageType.BILL_STATEMENT, parsed!!.messageType)
        assertEquals(4L, parsed.matchedCardId)
        assertEquals("AU Small Finance Bank", parsed.detectedBank)
        assertEquals(9420.0, parsed.amount!!, 0.01)
    }

    @Test
    fun `parses newly added payment gateways such as CheQ and PayZapp`() {
        val sms = "Thank you for your payment of Rs. 5,000 received for HDFC Bank Card xx4821 via CheQ Ref: CHQ88219900."
        val parsed = StatementTextParser.parse(sms, savedCards)

        assertNotNull(parsed)
        assertEquals(ParsedMessageType.PAYMENT_CONFIRMATION, parsed!!.messageType)
        assertEquals(PaymentApp.CHEQ, parsed.detectedPaymentApp)
        assertEquals(5000.0, parsed.amount!!, 0.01)
        assertEquals("CHQ88219900", parsed.transactionRef)
    }

    @Test
    fun `parses Axis Bank statement with INR Dr amounts and multiline Due on format`() {
        val axisCard = CreditCardEntity(5L, "Axis Bank", "Flipkart Axis", "1756", 120000.0, 1)
        val sms = """
            Your statement for Axis Bank Credit Card no. XX1756 is generated.
            Due on: 01-01-27
            Total amt: INR  Dr. 943.00
            Min amt due: INR  Dr. 100.00
            Pay at axis.bank.in/ccpaynow
            To view fees & charges: axis.bank.in/kfs
            To view/download statement: https://ccm.axis.bank.in/AXISBK/H3Rgigsr
        """.trimIndent()

        val classified = StatementTextParser.classify(sms, savedCards + axisCard)
        assertEquals(MessageClassification.BILL_STATEMENT, classified.classification)
        assertNotNull(classified.parsed)
        val parsed = classified.parsed!!
        assertEquals(ParsedMessageType.BILL_STATEMENT, parsed.messageType)
        assertEquals(5L, parsed.matchedCardId)
        assertEquals("Axis Bank", parsed.detectedBank)
        assertEquals("1756", parsed.lastFourDigits)
        assertEquals(943.0, parsed.amount!!, 0.01)
        assertEquals(100.0, parsed.minimumDue!!, 0.01)
        assertEquals("2027-01", parsed.billingMonth)
    }

    @Test
    fun `parses ICICI Bank statement with Statement is sent and Total of Rs or minimum of Rs`() {
        val iciciCard = CreditCardEntity(6L, "ICICI Bank", "Amazon Pay", "2002", 200000.0, 8)
        val sms = "ICICI Bank Credit Card XX2002 Statement is sent to vo******************45@gmail.com. " +
            "Total of Rs 28,235.50 or minimum of Rs 26,570.00 is due by 08-NOV-26."

        val classified = StatementTextParser.classify(sms, savedCards + iciciCard)
        assertEquals(MessageClassification.BILL_STATEMENT, classified.classification)
        assertNotNull(classified.parsed)
        val parsed = classified.parsed!!
        assertEquals(ParsedMessageType.BILL_STATEMENT, parsed.messageType)
        assertEquals(6L, parsed.matchedCardId)
        assertEquals("ICICI Bank", parsed.detectedBank)
        assertEquals("2002", parsed.lastFourDigits)
        assertEquals(28235.50, parsed.amount!!, 0.01)
        assertEquals(26570.00, parsed.minimumDue!!, 0.01)
        assertEquals("2026-11", parsed.billingMonth)
        assertTrue(parsed.confidencePercent >= 80)
    }

    @Test
    fun `on-device engine parses unseen bank wording and ignores available credit limit`() {
        val kotakCard = CreditCardEntity(7L, "Kotak Mahindra Bank", "League", "4321", 250000.0, 3)
        val sms = "Dear Customer, your Kotak Credit Card ending 4321 stmt for Dec-26 is out. " +
            "Pay Rs 14,500.00 or Rs 725.00 before Jan 15, 2027. Avl Lmt Rs 2,35,500.00."

        val classified = StatementTextParser.classify(sms, savedCards + kotakCard)
        assertEquals(MessageClassification.BILL_STATEMENT, classified.classification)
        assertNotNull(classified.parsed)
        val parsed = classified.parsed!!
        assertEquals(7L, parsed.matchedCardId)
        assertEquals(14500.0, parsed.amount!!, 0.01)
        assertEquals(725.0, parsed.minimumDue!!, 0.01)
        assertEquals("2027-01", parsed.billingMonth)
        assertTrue(parsed.confidencePercent >= 75)
    }

    @Test
    fun `on-device engine matches exact open bill and detects Full vs Partial vs Minimum Due payment`() {
        val now = 1_765_800_000_000L
        val hdfcCard = savedCards[0]
        val openBill = BillWithDetails(
            bill = CreditCardBillEntity(
                billId = 101L,
                cardId = hdfcCard.cardId,
                billingMonth = "2026-12",
                totalAmount = 25000.0,
                minimumDue = 1250.0,
                paidAmount = 0.0,
                remainingAmount = 25000.0,
                statementDate = now - 5L * 86_400_000L,
                dueDate = now + 10L * 86_400_000L,
                paymentStatus = BillStatus.UNPAID
            ),
            card = hdfcCard,
            transactions = emptyList()
        )

        // 1. Full Payment
        val fullSms = "Thank you! Payment of Rs. 25,000.00 received towards your HDFC Bank Credit Card XX4821 via CRED Ref: CRD112233."
        val fullResult = StatementTextParser.classify(fullSms, savedCards, openBills = listOf(openBill))
        assertEquals(MessageClassification.PAYMENT_BANK_CONFIRMED, fullResult.classification)
        assertEquals(101L, fullResult.matchedBillId)
        assertEquals(PaymentCoverage.FULL, fullResult.paymentCoverage)
        assertEquals(0.0, fullResult.parsed!!.remainingAfterPayment!!, 0.01)

        // 2. Partial Payment
        val partialSms = "HDFC Bank: Payment of Rs. 10,000.00 credited to your Credit Card XX4821. Ref: UPI998877."
        val partialResult = StatementTextParser.classify(partialSms, savedCards, openBills = listOf(openBill))
        assertEquals(MessageClassification.PAYMENT_BANK_CONFIRMED, partialResult.classification)
        assertEquals(101L, partialResult.matchedBillId)
        assertEquals(PaymentCoverage.PARTIAL, partialResult.paymentCoverage)
        assertEquals(15000.0, partialResult.parsed!!.remainingAfterPayment!!, 0.01)

        // 3. Minimum Due Payment
        val minSms = "Payment of Rs. 1,250.00 received towards HDFC Bank Credit Card XX4821."
        val minResult = StatementTextParser.classify(minSms, savedCards, openBills = listOf(openBill))
        assertEquals(MessageClassification.PAYMENT_BANK_CONFIRMED, minResult.classification)
        assertEquals(101L, minResult.matchedBillId)
        assertEquals(PaymentCoverage.MINIMUM_DUE, minResult.paymentCoverage)
        assertEquals(23750.0, minResult.parsed!!.remainingAfterPayment!!, 0.01)
    }
}
