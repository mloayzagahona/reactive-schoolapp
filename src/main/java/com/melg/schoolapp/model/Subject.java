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
@Table("SUBJECTS")
public class Subject extends Base {
  @Id private Long subjectId;
  @NonNull private String name;
  @NonNull private String code;
  @NonNull private int credits;
}
