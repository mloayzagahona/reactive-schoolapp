package com.melg.schoolapp.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;
import org.jspecify.annotations.NonNull;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;

@Data
@RequiredArgsConstructor
@NoArgsConstructor
// See Student: keep Jackson on default-ctor + setters, not the all-args ctor.
@JsonAutoDetect(creatorVisibility = JsonAutoDetect.Visibility.NONE)
@Table("RECORDS")
public class Record extends Base {
  @Id private Long recordId;
  @NonNull private Long semesterId;
  @NonNull private Long subjectId;
  @NonNull private Long studentId;
  @NonNull private String grade;
}
