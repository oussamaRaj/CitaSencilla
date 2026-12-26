package com.citafacil.support;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SupportReplyRepository extends JpaRepository<SupportReply, Long> {

    List<SupportReply> findByMessageIdInOrderById(Collection<Long> messageIds);
}
