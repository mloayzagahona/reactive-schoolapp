package com.melg.schoolapp.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;
import org.jspecify.annotations.NonNull;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

@Data
@RequiredArgsConstructor
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table("STUDENTS")
@JsonInclude(Include.NON_NULL)
// Jackson 3 (Boot 4) treats the @AllArgsConstructor/@RequiredArgsConstructor as an
// implicit properties-based creator when -parameters is on; partial request bodies
// (e.g. enroll sends only studentId + semester) would then feed null into the
// @NonNull-annotated fields and blow up in Lombok's generated null checks.
// creatorVisibility=NONE keeps Jackson 2 semantics: default ctor + setters only.
@JsonAutoDetect(creatorVisibility = JsonAutoDetect.Visibility.NONE)
public class Student extends Base  implements Persistable<Long> {
  @Id private Long studentId;
  @NonNull private String firstName;
  @NonNull private String lastName;
  @NonNull private String nationality;
  @NonNull private int totalCredits;
  
  // LONG, not String: the column is an INTEGER FK to SEMESTERS. H2 1.4 coerced
  // strings implicitly; H2 2.x (Boot 3.x+) rejects binding a String to INTEGER.
  // Uppercase: Spring Data R2DBC 2026.0 (Boot 4) quotes identifiers in generated
  // DML ("CURRENT_SEMESTER_ID"), and quoted names are case-sensitive — H2 stores
  // unquoted DDL identifiers as uppercase.
  @Column("CURRENT_SEMESTER_ID")
  private Long currentSemesterId;
  
  @Getter(value = AccessLevel.NONE)
  @Setter(value = AccessLevel.NONE)
  @Transient
  private Semester semester;

  public Semester getSemester() {
    return semester;
  }

  public void setSemester(Semester semester) {
    this.semester = semester;
  }
  
  //Student(Long, String, String, String, null, Semester)
  
  @Transient
  private boolean newStudent;

  @Override
  @Transient
  public boolean isNew() {
      return this.newStudent || studentId == null;
  }

  public Student setAsNew() {
      this.newStudent = true;
      return this;
  }

  @Override
  public Long getId() {
    return this.studentId;
  }
}
