package com.dobong.dobong.enrollment.dto;

import com.dobong.dobong.enrollment.FamilyRole;
import java.util.List;

/**
 * 내 가족 풀코스 정보 (F-0203). 가족끼리는 이름만 보여 줌
 *
 * @param role          LEADER(대표) / MEMBER(구성원)
 * @param leaderName    대표 이름. 대표가 탈퇴해 연결이 끊긴 구성원은 null
 * @param memberNames   대표에 연결된 구성원 이름 (나 포함, 연결된 순서). 연결이 끊긴 구성원은 빈 목록
 * @param size          대표 포함 인원. 연결이 끊긴 구성원은 1
 * @param maxSize       최대 인원 (대표 포함)
 * @param leaderMissing 대표가 탈퇴해 연결이 끊긴 구성원이면 true
 */
public record FamilyInfo(FamilyRole role, String leaderName, List<String> memberNames, int size, int maxSize,
		boolean leaderMissing) {
}
