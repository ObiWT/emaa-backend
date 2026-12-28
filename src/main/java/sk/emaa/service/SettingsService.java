package sk.emaa.service;

import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import sk.emaa.security.SchoolAccess;
import sk.emaa.dto.ChangeAddressDto;
import sk.emaa.dto.ChangePaymentsDto;
import sk.emaa.dto.MartialArtDto;
import sk.emaa.model.entity.tables.MartialArt;
import sk.emaa.model.entity.tables.School;
import sk.emaa.model.entity.tables.SchoolMartialArt;
import sk.emaa.model.entity.tables.UserAccount;
import sk.emaa.util.AppConstants;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SettingsService {

	private static final SchoolMartialArt SMA = SchoolMartialArt.SCHOOL_MARTIAL_ART;

	private final DSLContext dsl;
	private final PasswordEncoder passwordEncoder;
	private final SchoolAccess schoolAccess;

	/** @return false, ak súčasné heslo nesedí */
	public boolean changePassword(String username, String currentPassword, String newPassword) {
		String storedPassword = dsl.select(UserAccount.USER_ACCOUNT.PASSWORD)
				.from(UserAccount.USER_ACCOUNT)
				.where(UserAccount.USER_ACCOUNT.USERNAME.eq(username))
				.fetchOne(UserAccount.USER_ACCOUNT.PASSWORD);

		if (currentPassword == null || !passwordEncoder.matches(currentPassword, storedPassword)) {
			return false;
		}

		dsl.update(UserAccount.USER_ACCOUNT)
				.set(UserAccount.USER_ACCOUNT.PASSWORD, passwordEncoder.encode(newPassword))
				.where(UserAccount.USER_ACCOUNT.USERNAME.eq(username))
				.execute();
		return true;
	}

	public void changePayments(ChangePaymentsDto newPayments) {
		schoolAccess.checkMartialArt(newPayments.martialArtId());
		dsl.update(SMA)
				.set(SMA.CREDIT_PAYMENT, newPayments.credit())
				.set(SMA.MONTHLY_PAYMENT, newPayments.monthly())
				.set(SMA.YEARLY_PAYMENT, newPayments.yearly())
				.where(SMA.SCHOOL_ID.eq(schoolAccess.currentSchoolId()))
				.and(SMA.MARTIAL_ART_ID.eq(newPayments.martialArtId()))
				.execute();
	}

	public void changeAddress(Integer schoolId, ChangeAddressDto newAddress) {
		int updated = dsl.update(School.SCHOOL).set(School.SCHOOL.ADDRESS, newAddress.newAddress())
				.where(School.SCHOOL.ID.eq(schoolId)).execute();
		if (updated == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Škola s id=" + schoolId + " nenájdená");
		}
	}

	/** Celý spoločný zoznam umení; čo škola ešte neponúka, je neaktívne a bez cien. */
	public List<MartialArtDto> getMartialArts(Integer schoolId) {
		return dsl.select()
				.from(MartialArt.MARTIAL_ART)
				.leftJoin(SMA)
					.on(SMA.MARTIAL_ART_ID.eq(MartialArt.MARTIAL_ART.ID))
					.and(SMA.SCHOOL_ID.eq(schoolId))
				.where(MartialArt.MARTIAL_ART.PROGRAM_TYPE.eq(AppConstants.PROGRAM_TYPE_CONTINUOUS))
				.orderBy(MartialArt.MARTIAL_ART.ID.asc())
				.fetch(r -> mapToDto(r, schoolId));
	}

	public void updateMartialArtActive(Integer martialArtId, boolean active) {
		boolean exists = dsl.fetchExists(MartialArt.MARTIAL_ART, MartialArt.MARTIAL_ART.ID.eq(martialArtId));
		if (!exists) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND,
					"Bojové umenie s id=" + martialArtId + " nenájdené");
		}

		// pri prvom zapnutí sa umenie pridá do ponuky školy
		dsl.insertInto(SMA)
				.set(SMA.SCHOOL_ID, schoolAccess.currentSchoolId())
				.set(SMA.MARTIAL_ART_ID, martialArtId)
				.set(SMA.ACTIVE, active)
				.onConflict(SMA.SCHOOL_ID, SMA.MARTIAL_ART_ID)
				.doUpdate()
				.set(SMA.ACTIVE, active)
				.execute();
	}

	private MartialArtDto mapToDto(Record record, Integer schoolId) {
		return new MartialArtDto(record.get(MartialArt.MARTIAL_ART.ID), record.get(MartialArt.MARTIAL_ART.CODE),
				record.get(MartialArt.MARTIAL_ART.NAME), record.get(MartialArt.MARTIAL_ART.PROGRAM_TYPE),
				record.get(MartialArt.MARTIAL_ART.VARIANT), schoolId, Boolean.TRUE.equals(record.get(SMA.ACTIVE)),
				record.get(SMA.CREDIT_PAYMENT), record.get(SMA.MONTHLY_PAYMENT), record.get(SMA.YEARLY_PAYMENT),
				record.get(MartialArt.MARTIAL_ART.COLOR));
	}
}