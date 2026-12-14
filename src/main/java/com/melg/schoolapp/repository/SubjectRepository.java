package com.melg.schoolapp.repository;

import com.melg.schoolapp.model.Subject;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SubjectRepository extends ReactiveCrudRepository<Subject, Long> {}
