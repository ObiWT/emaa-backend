package sk.emaa.service;

import java.util.List;

import org.jooq.DSLContext;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import sk.emaa.dto.SchoolDto;
import sk.emaa.model.entity.tables.School;
import sk.emaa.model.entity.tables.records.SchoolRecord;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SchoolService {
	
	private final DSLContext dsl;

    /** Všetky školy, len pre admina (stráži SecurityConfig). */
    public List<SchoolDto> getSchools() {
        return dsl.selectFrom(School.SCHOOL)
                .orderBy(School.SCHOOL.NAME.asc())
                .fetch(this::mapToDto);
    }

    public SchoolDto getSchool(int schoolId) {
    	SchoolRecord school = dsl.selectFrom(School.SCHOOL)
                .where(School.SCHOOL.ID.eq(schoolId))
                .fetchOne();
		return school != null ? mapToDto(school) : null; // alebo Optional<StudentDto>
    }

    
    private SchoolDto mapToDto(SchoolRecord record) {
    	SchoolDto dto = new SchoolDto(
	    	record.getId(),
	    	record.getName(),
		    record.getAddress()
		);
	    return dto;
	}

}
