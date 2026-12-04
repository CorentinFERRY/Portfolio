package io.github.corentinferry.selection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

/**
 * Stores only the stable GitHub repository id, so renaming a repository cannot break a selection.
 *
 * <p>The id is assigned, never generated, so Spring Data would take every
 * instance for an existing row and save it with a merge: a read, then an
 * insert only if the read found nothing. A new selection is persisted
 * instead, so that a concurrent insert of the same id always ends in a
 * primary key violation the caller can recognise, never in a silent read.
 * An instance read from the database is not new, otherwise
 * SimpleJpaRepository.delete() would skip it.
 */
@Entity
@Table(name = "repository_selection")
public class RepositorySelection implements Persistable<Long> {

	@Id
	@Column(name = "github_id")
	private long githubId;

	@Transient
	private boolean isNew = true;

	protected RepositorySelection() {
	}

	public RepositorySelection(long githubId) {
		this.githubId = githubId;
	}

	public long githubId() {
		return githubId;
	}

	@Override
	public Long getId() {
		return githubId;
	}

	@Override
	public boolean isNew() {
		return isNew;
	}

	/**
	 * Not @PostPersist: for an assigned id, Hibernate runs it only after the
	 * insert, at flush, and an entity persisted then deleted in the same
	 * transaction would still look new and be skipped.
	 */
	@PostLoad
	@PrePersist
	void markNotNew() {
		isNew = false;
	}

}
