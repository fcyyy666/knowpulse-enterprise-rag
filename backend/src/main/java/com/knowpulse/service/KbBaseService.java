package com.knowpulse.service;

import com.knowpulse.dto.KbBaseRequest;
import com.knowpulse.dto.KbBaseVO;

import java.util.List;

public interface KbBaseService {

    List<KbBaseVO> listAll();

    KbBaseVO create(KbBaseRequest request, Long creatorId);

    KbBaseVO update(Long id, KbBaseRequest request);

    void delete(Long id);
}
