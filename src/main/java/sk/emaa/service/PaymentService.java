package sk.emaa.service;

import org.jooq.DSLContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import sk.emaa.security.SchoolAccess;
import sk.emaa.dto.CreditTransactionDto;
import sk.emaa.model.entity.tables.CreditTransaction;
import sk.emaa.model.entity.tables.StudentMartialArt;
import sk.emaa.model.entity.tables.records.CreditTransactionRecord;
import sk.emaa.util.AppConstants;

@Service
@RequiredArgsConstructor
public class PaymentService {
	
    private final DSLContext dsl;
    private final SchoolAccess schoolAccess;
	
    public CreditTransactionRecord payForMonth(CreditTransactionDto creditTransactionDto) {
        schoolAccess.checkStudent(creditTransactionDto.studentId());
        schoolAccess.checkMartialArt(creditTransactionDto.martialArtId());

        checkPeriod(creditTransactionDto.periodYear() != null && creditTransactionDto.periodMonth() != null
            && creditTransactionDto.periodMonth() >= 1 && creditTransactionDto.periodMonth() <= 12);

        boolean exists = dsl.fetchExists(
            dsl.selectOne()
               .from(CreditTransaction.CREDIT_TRANSACTION)
               .where(CreditTransaction.CREDIT_TRANSACTION.STUDENT_ID.eq(creditTransactionDto.studentId()))
               .and(CreditTransaction.CREDIT_TRANSACTION.MARTIAL_ART_ID.eq(creditTransactionDto.martialArtId()))
               .and(CreditTransaction.CREDIT_TRANSACTION.PERIOD_MONTH.eq(creditTransactionDto.periodMonth()))
               .and(CreditTransaction.CREDIT_TRANSACTION.PERIOD_YEAR.eq(creditTransactionDto.periodYear()))
               .and(CreditTransaction.CREDIT_TRANSACTION.PAYMENT_TYPE.eq(AppConstants.paymentType_monthly))
        );

        if (exists) {
            throw new IllegalStateException(
                "Platba za mesiac " + creditTransactionDto.periodMonth() + "/" + creditTransactionDto.periodYear() + " už bola zadaná."
            );
        }

        return dsl.insertInto(CreditTransaction.CREDIT_TRANSACTION)
                  .set(CreditTransaction.CREDIT_TRANSACTION.STUDENT_ID, creditTransactionDto.studentId())
                  .set(CreditTransaction.CREDIT_TRANSACTION.MARTIAL_ART_ID, creditTransactionDto.martialArtId())
                  .set(CreditTransaction.CREDIT_TRANSACTION.AMOUNT, creditTransactionDto.amount())
                  .set(CreditTransaction.CREDIT_TRANSACTION.TRANSACTION_TYPE, AppConstants.TRANSACTION_TYPE_PAYMENT)
                  .set(CreditTransaction.CREDIT_TRANSACTION.PERIOD_MONTH, creditTransactionDto.periodMonth())
                  .set(CreditTransaction.CREDIT_TRANSACTION.PERIOD_YEAR, creditTransactionDto.periodYear())
                  .set(CreditTransaction.CREDIT_TRANSACTION.PAYMENT_TYPE, AppConstants.paymentType_monthly)
                  .returning()
                  .fetchOne();
    }
	
    public CreditTransactionRecord payForYear(CreditTransactionDto creditTransactionDto) {
        schoolAccess.checkStudent(creditTransactionDto.studentId());
        schoolAccess.checkMartialArt(creditTransactionDto.martialArtId());

        checkPeriod(creditTransactionDto.periodYear() != null);

        boolean exists = dsl.fetchExists(
            dsl.selectOne()
               .from(CreditTransaction.CREDIT_TRANSACTION)
               .where(CreditTransaction.CREDIT_TRANSACTION.STUDENT_ID.eq(creditTransactionDto.studentId()))
               .and(CreditTransaction.CREDIT_TRANSACTION.MARTIAL_ART_ID.eq(creditTransactionDto.martialArtId()))
               .and(CreditTransaction.CREDIT_TRANSACTION.PERIOD_YEAR.eq(creditTransactionDto.periodYear()))
               .and(CreditTransaction.CREDIT_TRANSACTION.PAYMENT_TYPE.eq(AppConstants.paymentType_yearly))
        );

        if (exists) {
            throw new IllegalStateException(
                "Platba za rok " + creditTransactionDto.periodYear() + " už bola zadaná."
            );
        }
		
        return dsl.insertInto(CreditTransaction.CREDIT_TRANSACTION)
                  .set(CreditTransaction.CREDIT_TRANSACTION.STUDENT_ID, creditTransactionDto.studentId())
                  .set(CreditTransaction.CREDIT_TRANSACTION.MARTIAL_ART_ID, creditTransactionDto.martialArtId())
                  .set(CreditTransaction.CREDIT_TRANSACTION.AMOUNT, creditTransactionDto.amount())
                  .set(CreditTransaction.CREDIT_TRANSACTION.TRANSACTION_TYPE, AppConstants.TRANSACTION_TYPE_PAYMENT)
                  .set(CreditTransaction.CREDIT_TRANSACTION.PERIOD_YEAR, creditTransactionDto.periodYear())
                  .set(CreditTransaction.CREDIT_TRANSACTION.PAYMENT_TYPE, AppConstants.paymentType_yearly)
                  .returning()
                  .fetchOne();
    }
	
    public CreditTransactionDto getLastPayment(int studentId, int martialArtId) {
        schoolAccess.checkStudent(studentId);
        schoolAccess.checkMartialArt(martialArtId);

        // paymentType čítame zo STUDENT_MARTIAL_ART
        String paymentType = dsl.select(StudentMartialArt.STUDENT_MARTIAL_ART.PAYMENT_TYPE)
            .from(StudentMartialArt.STUDENT_MARTIAL_ART)
            .where(StudentMartialArt.STUDENT_MARTIAL_ART.STUDENT_ID.eq(studentId))
            .and(StudentMartialArt.STUDENT_MARTIAL_ART.MARTIAL_ART_ID.eq(martialArtId))
            .fetchOneInto(String.class);

        if (AppConstants.paymentType_monthly.equals(paymentType)) {
            CreditTransactionRecord record = dsl.selectFrom(CreditTransaction.CREDIT_TRANSACTION)
                .where(CreditTransaction.CREDIT_TRANSACTION.STUDENT_ID.eq(studentId))
                .and(CreditTransaction.CREDIT_TRANSACTION.MARTIAL_ART_ID.eq(martialArtId))
                .and(CreditTransaction.CREDIT_TRANSACTION.PAYMENT_TYPE.eq(AppConstants.paymentType_monthly))
                .orderBy(
                    CreditTransaction.CREDIT_TRANSACTION.PERIOD_YEAR.desc(),
                    CreditTransaction.CREDIT_TRANSACTION.PERIOD_MONTH.desc()
                )
                .limit(1)
                .fetchOne();
            return record != null ? mapToDto(record) : null;

        } else if (AppConstants.paymentType_yearly.equals(paymentType)) {
            CreditTransactionRecord record = dsl.selectFrom(CreditTransaction.CREDIT_TRANSACTION)
                .where(CreditTransaction.CREDIT_TRANSACTION.STUDENT_ID.eq(studentId))
                .and(CreditTransaction.CREDIT_TRANSACTION.MARTIAL_ART_ID.eq(martialArtId))
                .and(CreditTransaction.CREDIT_TRANSACTION.PAYMENT_TYPE.eq(AppConstants.paymentType_yearly))
                .orderBy(CreditTransaction.CREDIT_TRANSACTION.PERIOD_YEAR.desc())
                .limit(1)
                .fetchOne();
            return record != null ? mapToDto(record) : null;

        } else {
            CreditTransactionRecord record = dsl.selectFrom(CreditTransaction.CREDIT_TRANSACTION)
                .where(CreditTransaction.CREDIT_TRANSACTION.STUDENT_ID.eq(studentId))
                .and(CreditTransaction.CREDIT_TRANSACTION.MARTIAL_ART_ID.eq(martialArtId))
                .and(CreditTransaction.CREDIT_TRANSACTION.PAYMENT_TYPE.eq(paymentType))
                .orderBy(CreditTransaction.CREDIT_TRANSACTION.CREATED_AT.desc())
                .limit(1)
                .fetchOne();
            return record != null ? mapToDto(record) : null;
        }
    }

    private void checkPeriod(boolean valid) {
        if (!valid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }

    private CreditTransactionDto mapToDto(CreditTransactionRecord record) {
        return new CreditTransactionDto(
            record.getId(),
            record.getStudentId(),
            record.getMartialArtId(),
            record.getAmount(),
            record.getPeriodMonth(),
            record.getPeriodYear(),
            record.getCreatedAt()
        );
    }
}