package com.solux31th.audiya.domain.persona.repository;

import com.solux31th.audiya.domain.persona.entity.PersonaName;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PersonaNameRepository extends JpaRepository<PersonaName, Long> {
  List<PersonaName> findAllByUser_Id(Long userId);
  Optional<PersonaName> findByUser_IdAndPersona_Id(Long userId, Long personaId);
}
