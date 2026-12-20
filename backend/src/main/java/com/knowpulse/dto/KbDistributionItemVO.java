package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KbDistributionItemVO {
    private Long kbId;
    private String kbName;
    private int docCount;
    private int chunkCount;
}
