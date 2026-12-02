package com.amienigma.hub.repo;

import com.amienigma.hub.domain.PostReport;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PostReportRepository extends JpaRepository<PostReport, Long> {
    List<PostReport> findByResolvedFalseOrderByCreatedAtAsc();
    boolean existsByPostIdAndReporterId(Long postId, Long reporterId);
    long countByResolvedFalse();
}
