package org.donriro.nastavnik.event.repository;

import org.donriro.nastavnik.event.entity.EventSpeaker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface EventSpeakerRepository extends JpaRepository<EventSpeaker, Long> {

    List<EventSpeaker> findAllByEvent_IdInOrderByEvent_IdAscSortOrderAscIdAsc(Collection<Long> eventIds);
}
