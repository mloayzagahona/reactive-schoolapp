package com.melg.schoolapp.repository;

import com.melg.schoolapp.model.Semester;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SemesterRepository extends ReactiveCrudRepository<Semester, Long> {}
