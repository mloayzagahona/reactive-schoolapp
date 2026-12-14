package com.melg.schoolapp.model;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Data
@RequiredArgsConstructor
@NoArgsConstructor
// See Student: keep Jackson on default-ctor + setters, not the all-args ctor.
@JsonAutoDetect(creatorVisibility = JsonAutoDetect.Visibility.NONE)
@Table("SEMESTERS")
public class Semester extends Base {
  @Id private Long semesterId;
  @NonNull private String name;
  @NonNull private int year;
  @NonNull private int period;
}
