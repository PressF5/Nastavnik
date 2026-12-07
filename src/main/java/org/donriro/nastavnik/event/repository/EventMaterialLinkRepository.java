package org.donriro.nastavnik.event.repository;

import org.donriro.nastavnik.event.entity.EventMaterialLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface EventMaterialLinkRepository extends JpaRepository<EventMaterialLink, Long> {

    List<EventMaterialLink> findAllByEvent_IdInOrderByEvent_IdAscSortOrderAscIdAsc(Collection<Long> eventIds);
}