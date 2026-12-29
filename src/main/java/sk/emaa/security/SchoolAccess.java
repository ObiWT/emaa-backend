package sk.emaa.security;

import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Table;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import sk.emaa.model.entity.tables.Attendance;
import sk.emaa.model.entity.tables.SchoolMartialArt;
import sk.emaa.model.entity.tables.Student;
import sk.emaa.model.entity.tables.Training;

/**
 * Stráži, aby prihlásený používateľ pracoval len s údajmi svojej školy.
 * Admin pracuje so školou, ktorú si vybral (hlavička X-School-Id).
 * Na cudzie údaje odpovedá 404, rovnako ako na neexistujúce.
 */
@Component
@RequiredArgsConstructor
public class SchoolAccess {

    private final DSLContext dsl;

    /** ID školy z tokenu (pri adminovi vybranej), do Authentication ho ukladá JwtAuthenticationFilter. */
    public int currentSchoolId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getDetails() instanceof Integer schoolId) {
            return schoolId;
        }
        throw notFound();
    }

    public void checkSchool(Integer schoolId) {
        if (schoolId == null || schoolId != currentSchoolId()) {
            throw notFound();
        }
    }

    public void checkStudent(Integer studentId) {
        check(studentId, Student.STUDENT,
            Student.STUDENT.ID.eq(studentId).and(Student.STUDENT.SCHOOL_ID.eq(currentSchoolId())));
    }

    /** Umenie zo spoločného zoznamu, ktoré má škola vo svojej ponuke (aj vypnuté). */
    public void checkMartialArt(Integer martialArtId) {
        check(martialArtId, SchoolMartialArt.SCHOOL_MARTIAL_ART,
            SchoolMartialArt.SCHOOL_MARTIAL_ART.MARTIAL_ART_ID.eq(martialArtId)
                .and(SchoolMartialArt.SCHOOL_MARTIAL_ART.SCHOOL_ID.eq(currentSchoolId())));
    }

    public void checkTraining(Integer trainingId) {
        check(trainingId, Training.TRAINING,
            Training.TRAINING.ID.eq(trainingId).and(Training.TRAINING.SCHOOL_ID.eq(currentSchoolId())));
    }

    /** Dochádzka musí patriť k danému tréningu a tréning k škole používateľa. */
    public void checkAttendance(Integer attendanceId, Integer trainingId) {
        checkTraining(trainingId);
        check(attendanceId, Attendance.ATTENDANCE,
            Attendance.ATTENDANCE.ID.eq(attendanceId).and(Attendance.ATTENDANCE.TRAINING_ID.eq(trainingId)));
    }

    private void check(Integer id, Table<?> table, Condition condition) {
        if (id == null || !dsl.fetchExists(table, condition)) {
            throw notFound();
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

}
