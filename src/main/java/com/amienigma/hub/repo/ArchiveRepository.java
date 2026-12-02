package com.amienigma.hub.repo;

import com.amienigma.hub.domain.ArchiveEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface ArchiveRepository extends JpaRepository<ArchiveEntry, Long> {
    Optional<ArchiveEntry> findBySlug(String slug);

    List<ArchiveEntry> findByProjectSlugOrderBySortDateAsc(String projectSlug);

    List<ArchiveEntry> findAllByOrderBySortDateAscIdAsc();

    @Query("select distinct t from ArchiveEntry e join e.tags t order by t")
    List<String> allTags();

    @Query("select e.era from ArchiveEntry e group by e.era order by min(e.sortDate)")
    List<String> allEras();
}
