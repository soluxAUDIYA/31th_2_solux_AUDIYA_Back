package com.solux31th.audiya.domain.persona.repository;

import com.solux31th.audiya.domain.persona.entity.AiPersona;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiPersonaRepository extends JpaRepository<AiPersona, Long> {
  List<AiPersona> findAllByOrderByIdAsc();
}
