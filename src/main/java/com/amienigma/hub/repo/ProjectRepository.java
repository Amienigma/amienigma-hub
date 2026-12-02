package com.amienigma.hub.repo;

import com.amienigma.hub.domain.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {
    List<Project> findAllByOrderByPositionAsc();
    Optional<Project> findBySlug(String slug);
}
