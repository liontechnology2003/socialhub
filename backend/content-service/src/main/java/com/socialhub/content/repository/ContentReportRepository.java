package com.socialhub.content.repository;

import com.socialhub.content.domain.ContentReport;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContentReportRepository extends JpaRepository<ContentReport, UUID> {}
