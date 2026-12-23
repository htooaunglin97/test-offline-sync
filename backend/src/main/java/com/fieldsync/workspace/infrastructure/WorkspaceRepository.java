package com.fieldsync.workspace.infrastructure;

import java.util.UUID;

import com.fieldsync.workspace.domain.Workspace;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkspaceRepository extends JpaRepository<Workspace, UUID> {

}
