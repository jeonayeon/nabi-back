package com.nabi.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.ProblemUploadRequestDto;
import com.nabi.dto.ProblemUploadResponseDto;

import com.nabi.entity.Member;
import com.nabi.entity.Plan;
import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.RecognitionJob;
import com.nabi.entity.Study;
import com.nabi.entity.Subject;
import com.nabi.entity.SubjectPlan;
import com.nabi.entity.SubmissionFile;

import com.nabi.repository.MemberRepository;
import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.RecognitionJobRepository;
import com.nabi.repository.StudyRepository;
import com.nabi.repository.SubjectRepository;
import com.nabi.repository.SubmissionFileRepository;
import com.nabi.service.credit.RecognitionCreditService;
import com.nabi.service.membership.MembershipService;
import com.nabi.dto.membership.MembershipCurrentDto;

import com.nabi.util.FileStorageUtil;
import com.nabi.util.FileValidationUtil;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.context.ApplicationEventPublisher;
import com.nabi.event.RecognitionRequestedEvent;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProblemUploadServiceImpl
        implements ProblemUploadService {

    private final MemberRepository memberRepository;
    private final SubjectRepository subjectRepository;
    private final StudyRepository studyRepository;

    private final ProblemSubmissionRepository problemSubmissionRepository;
    private final SubmissionFileRepository submissionFileRepository;
    private final RecognitionJobRepository recognitionJobRepository;

    // 인식 크레딧 관리 서비스
    private final RecognitionCreditService recognitionCreditService;
    private final MembershipService membershipService;

    private final ApplicationEventPublisher eventPublisher;

    private final FileStorageUtil fileStorageUtil;
    private final FileValidationUtil fileValidationUtil;

    // 최대 업로드 파일 개수
    private static final int MAX_FILE_COUNT = 10;

    // 파일당 최대 용량 : 10MB
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    // 직접 입력 최대 허용 글자 수
    private static final int MAX_TEXT_LENGTH = 20000;

    // ========================================
    // 1. 문제 업로드
    // ========================================
    @Override
    @Transactional
    public ProblemUploadResponseDto uploadProblem(
            Long memberId,
            ProblemUploadRequestDto request) {

        // 1-1. 요청 데이터 검증
        validateRequest(request);

        // 1-2. 회원 정보 확인
        if (memberId == null) {
            throw new IllegalArgumentException(
                    "회원 정보가 없습니다.");
        }

        // 회원 단위 잠금 조회
        Member member = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "존재하지 않는 회원입니다."));

        // 진행 중 또는 추가 결제 대기 작업 확인
        List<RecognitionJob> outstandingJobs =
                recognitionJobRepository.findOutstandingJobs(memberId);

        if (!outstandingJobs.isEmpty()) {

            RecognitionJob outstandingJob =
                    outstandingJobs.get(0);

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "진행 중이거나 추가 결제가 필요한 인식 작업이 있습니다. "
                    + "기존 작업을 먼저 완료해 주세요. "
                    + "제출 ID: " + outstandingJob.getSubmissionId()
            );
        }

        // 1-3. 과목 정보 확인
        Subject subject = subjectRepository
                .findById(request.getSubjectCode())
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "존재하지 않는 과목입니다."));

        // 1-4. 학습 플랜 정보 검증
        Study study = validateStudy(request, memberId);

        // 1-5. 업로드 파일 목록
        List<MultipartFile> files = request.getFiles() == null
                ? Collections.emptyList()
                : request.getFiles();

        // 파일별 실제 업로드 페이지 수 관리
        List<Integer> filePageCounts = new ArrayList<>();


	     // IMAGE / PDF 입력인 경우에만 파일 검증
	     if (!"TEXT".equals(request.getInputType())) {

             // 회원 등급에 따라 DB 정책을 적용. 인식 비용 차감 전에 검증한다.
             MembershipCurrentDto limits = membershipService.getCurrentMembership(memberId);
             int imageLimit = requireUploadLimit(limits.getImageUploadLimit(), "이미지");
             int pdfLimit = requireUploadLimit(limits.getPdfPageLimit(), "PDF");
             int sizeLimitMb = requireUploadLimit(limits.getImageSizeLimit(), "파일 크기");
             int fileLimit = "PDF".equals(request.getInputType()) ? pdfLimit : imageLimit;

             if (files.size() > fileLimit) {
                 throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                         "한 번에 최대 " + fileLimit + "개까지 업로드할 수 있습니다.");
             }

             for (MultipartFile file : files) {
                 if (file.getSize() > sizeLimitMb * 1024L * 1024L) {
                     throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                         "파일당 최대 " + sizeLimitMb + "MB까지 업로드할 수 있습니다.");
                 }
             }

	         // 전체 PDF 페이지 수
	         int totalPdfPages = 0;

	         // 실제 파일 내용 검증
	         for (MultipartFile file : files) {

	             // 파일 검증 및 PDF 실제 페이지 수 반환
	             int validatedPageCount =
	                     fileValidationUtil.validateFile(file);

	             // PDF인 경우 페이지 수 누적
	             totalPdfPages += validatedPageCount;

	             // 전체 PDF 페이지 수 검증
	             fileValidationUtil.validateTotalPdfPages(totalPdfPages);
                 if (totalPdfPages > pdfLimit) {
                     throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                             "PDF 합산 페이지는 최대 " + pdfLimit + "페이지까지 업로드할 수 있습니다.");
                 }

	             // 이미지는 1페이지, PDF는 실제 페이지 수 저장
	             filePageCounts.add(
	                     validatedPageCount == 0
	                             ? 1
	                             : validatedPageCount
	             );
	         }

	         // 중복 파일 검증
	         fileValidationUtil.validateDuplicateFiles(files);
	     }


	     // 1-6. 문제 제출 기본 정보 생성
	     ProblemSubmission submission = ProblemSubmission.builder()

	             .member(member)

	             .study(study)

	             .subjectCode(subject)

	             .inputType(request.getInputType())

	             // 직접 입력 유형인 경우에만 원본 저장
	             .originalText(
	                 "TEXT".equals(request.getInputType())
	                     ? request.getProblemText()
	                     : null
	             )

	             .learningType(request.getLearningType())

	             .status("DRAFT")

	             .build();


	     // 문제 제출 정보 DB 저장
	     submission = problemSubmissionRepository.save(submission);


        // ========================================
        // 1-8. 저장된 파일 목록 관리
        // ========================================
        List<String> savedStorageKeys = new ArrayList<>();

        // DB 롤백 발생 시 실제 저장 파일 삭제
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCompletion(int status) {

                        if (status == STATUS_ROLLED_BACK) {

                            for (String storageKey : savedStorageKeys) {

                                try {

                                    fileStorageUtil.deleteFile(storageKey);

                                } catch (IOException | RuntimeException e) {

                                    log.error(
                                            "파일 삭제 실패: {}",
                                            storageKey,
                                            e);
                                }
                            }
                        }
                    }
                });


        // ========================================
        // 1-9. 실제 파일 저장 및 DB 정보 저장
        // ========================================
        int sortNo = 1;

        for (MultipartFile file : files) {

            try {

                // 실제 파일 저장
                String storageKey = fileStorageUtil.saveFile(file);

                // 저장된 파일 목록에 추가
                savedStorageKeys.add(storageKey);

                // 업로드 파일 정보 생성
                SubmissionFile submissionFile = SubmissionFile.builder()
                        .submission(submission)
                        .member(member)
                        .originalName(file.getOriginalFilename())
                        .storageKey(storageKey)
                        .mimeType(file.getContentType())
                        .fileSize(file.getSize())
                        .pageCount(filePageCounts.get(sortNo - 1))
                        .sortNo(sortNo)
                        .build();

                // 파일 정보 DB 저장
                submissionFileRepository.save(submissionFile);

                sortNo++;

            } catch (IOException e) {

                throw new IllegalStateException(
                        "파일 저장 중 오류가 발생했습니다.", e);
            }
        }


	     // ========================================
	     // 1-10. OCR 인식 작업 생성
	     // ========================================
	     RecognitionJob recognitionJob = RecognitionJob.builder()
	             .submissionId(submission.getSubmissionId())
	             .status("PENDING")
	             .build();

	     recognitionJob = recognitionJobRepository.save(recognitionJob);


	     // ========================================
	     // 1-10-1. AI 인식 기본 크레딧 선차감
	     // ========================================
	     recognitionCreditService.reserveBase(
	             memberId,
	             recognitionJob.getJobId()
	     );


	     // ========================================
	     // AI 인식 작업 이벤트 발행
	     // ========================================

	     // 최대 인식 가능 문항 수
	     int maxQuestions = 30;

        eventPublisher.publishEvent(
            new RecognitionRequestedEvent(
            		recognitionJob.getJobId(),
                maxQuestions
            )
        );


        // ========================================
        // 1-11. 업로드 결과 반환
        // ========================================
        return ProblemUploadResponseDto.builder()
                .submissionId(submission.getSubmissionId())
                .jobId(recognitionJob.getJobId())
                .status(recognitionJob.getStatus())
                .fileCount(files.size())
                .build();
    }


    // 정책 누락/잘못된 값이 있더라도 무제한 업로드가 되지 않도록 검증
    private int requireUploadLimit(Integer value, String label) {
        if (value == null || value < 1 || value > 10) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    label + " 업로드 제한 정책을 확인해 주세요.");
        }
        return value;
    }

    // ========================================
    // 2. 요청 데이터 검증
    // ========================================
    private void validateRequest(ProblemUploadRequestDto request) {

        // 요청 정보 확인
        if (request == null) {
            throw new IllegalArgumentException(
                    "요청 정보가 없습니다.");
        }

        // 과목 선택 확인
        if (request.getSubjectCode() == null
                || request.getSubjectCode().isBlank()) {

            throw new IllegalArgumentException(
                    "과목을 선택해 주세요.");
        }

        // 학습 유형 검증
        String learningType = request.getLearningType();

        if (!"JEONGSI".equals(learningType)
                && !"NAESIN".equals(learningType)
                && !"GENERAL".equals(learningType)) {

            throw new IllegalArgumentException(
                    "잘못된 학습 유형입니다.");
        }

        // 입력 유형 검증
        String inputType = request.getInputType();

        if (!"IMAGE".equals(inputType)
                && !"PDF".equals(inputType)
                && !"TEXT".equals(inputType)) {

            throw new IllegalArgumentException(
                    "잘못된 입력 유형입니다.");
        }

        List<MultipartFile> files = request.getFiles();

        // 파일 존재 여부
        boolean hasFiles = files != null
                && !files.isEmpty();

        // 직접 입력 내용 존재 여부
        boolean hasText = request.getProblemText() != null
                && !request.getProblemText().isBlank();

        // 파일과 직접 입력 동시 사용 방지
        if (hasFiles && hasText) {

            throw new IllegalArgumentException(
                    "파일 업로드와 직접 입력 중 하나만 선택해 주세요.");
        }


	     // 직접 입력 검증
	     if ("TEXT".equals(inputType)) {

	         // 직접 입력 원본 존재 여부 검증
	         if (!hasText || hasFiles) {

	             throw new IllegalArgumentException(
	                 "문제 내용을 직접 입력해 주세요."
	             );
	         }


	         // 직접 입력 원본 조회
	         String problemText = request.getProblemText();


	         // 최대 입력 글자 수 검증
	         int textLength = problemText.codePointCount(
	             0,
	             problemText.length()
	         );

	         if (textLength > MAX_TEXT_LENGTH) {

	             throw new IllegalArgumentException(
	                 "직접 입력 내용은 20,000자를 초과할 수 없습니다."
	             );
	         }


	         // 직접 입력 지원 과목 검증
	         String subjectCode = request.getSubjectCode();

	         if (!"KOREAN".equals(subjectCode)
	                 && !"ENGLISH".equals(subjectCode)
	                 && !"MATH".equals(subjectCode)) {

	             throw new IllegalArgumentException(
	                     "지원하지 않는 과목 코드입니다."
	             );
	         }


	         // 직접 입력 검증 완료
	         return;
	     }


        // 업로드 파일 존재 확인
        if (!hasFiles) {

            throw new IllegalArgumentException(
                    "업로드할 파일을 선택해 주세요.");
        }

        // 최대 파일 개수 검증
        if (files.size() > MAX_FILE_COUNT) {

            throw new IllegalArgumentException(
            		"파일은 최대 " + MAX_FILE_COUNT + "개까지 업로드할 수 있습니다.");
        }

        // 개별 파일 검증
        for (MultipartFile file : files) {

            // 빈 파일 검증
            if (file == null || file.isEmpty()) {

                throw new IllegalArgumentException(
                        "빈 파일은 업로드할 수 없습니다.");
            }

            // 파일 용량 검증
            if (file.getSize() > MAX_FILE_SIZE) {

                throw new IllegalArgumentException(
                        "파일 용량은 10MB를 초과할 수 없습니다.");
            }

            // 원본 파일명 검증
            String originalName = file.getOriginalFilename();

            if (originalName == null
                    || originalName.isBlank()
                    || originalName.length() > 255) {

                throw new IllegalArgumentException(
                        "잘못된 파일명입니다.");
            }

            // MIME 타입 및 확장자 확인
            String mimeType = file.getContentType();

            String fileName = originalName
                    .toLowerCase(java.util.Locale.ROOT);

            // 이미지 검증
            if ("IMAGE".equals(inputType)) {

                boolean isJpeg = "image/jpeg".equals(mimeType)
                        && (fileName.endsWith(".jpg")
                        || fileName.endsWith(".jpeg"));

                boolean isPng = "image/png".equals(mimeType)
                        && fileName.endsWith(".png");

                if (!isJpeg && !isPng) {

                    throw new IllegalArgumentException(
                            "JPG, JPEG, PNG 파일만 업로드할 수 있습니다.");
                }
            }

            // PDF 검증
            if ("PDF".equals(inputType)) {

                if (!"application/pdf".equals(mimeType)
                        || !fileName.endsWith(".pdf")) {

                    throw new IllegalArgumentException(
                            "PDF 파일만 업로드할 수 있습니다.");
                }
            }
        }
    }


    // ========================================
    // 3. 학습 플랜 정보 검증
    // ========================================
    private Study validateStudy(
            ProblemUploadRequestDto request,
            Long memberId) {

        Long studyId = request.getStudyId();
        String learningType = request.getLearningType();

        // 3-1. 일반 문제풀이
        // 일반 문제풀이는 학습 플랜과 연결하지 않음
        if ("GENERAL".equals(learningType)) {

            if (studyId != null) {

                throw new IllegalArgumentException(
                        "일반 문제풀이는 학습 플랜과 연결할 수 없습니다.");
            }

            return null;
        }

        // 3-2. 정시 및 수시 학습 ID 확인
        if (studyId == null) {

            throw new IllegalArgumentException(
                    "연결된 학습 정보가 없습니다.");
        }

        // 3-3. 학습 정보 조회
        Study study = studyRepository.findById(studyId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "존재하지 않는 학습 정보입니다."));

        // 3-4. 학습 활성화 여부 확인
        if (!Boolean.TRUE.equals(study.getIsActive())) {

            throw new IllegalArgumentException(
                    "비활성화된 학습 정보입니다.");
        }

        // 3-5. 연결된 학습 플랜 조회
        Plan plan = study.getPlan();

        if (plan == null) {

            throw new IllegalArgumentException(
                    "연결된 학습 플랜이 없습니다.");
        }

        // 3-6. 학습 플랜 회원 소유권 검증
        if (plan.getMember() == null
                || !Objects.equals(
                        plan.getMember().getMemberId(),
                        memberId)) {

            throw new IllegalArgumentException(
                    "사용할 수 없는 학습 플랜입니다.");
        }

        // 3-7. 학습 플랜 활성화 상태 검증
        if (!"ACTIVE".equals(plan.getStatus())) {

            throw new IllegalArgumentException(
                    "활성화된 학습 플랜이 아닙니다.");
        }

        // 3-8. 정시 및 수시 유형 일치 여부 검증
        if (!learningType.equals(plan.getPlanType())) {

            throw new IllegalArgumentException(
                    "문제풀이 유형과 학습 플랜 유형이 일치하지 않습니다.");
        }

        // 3-9. 과목별 학습 플랜 조회
        SubjectPlan subjectPlan = study.getSubjectPlan();

        if (subjectPlan == null
                || subjectPlan.getSubjectCode() == null) {

            throw new IllegalArgumentException(
                    "과목별 학습 플랜 정보가 없습니다.");
        }

        // 3-10. 선택 과목과 학습 과목 일치 여부 검증
        String studySubjectCode = subjectPlan
                .getSubjectCode()
                .getSubjectCode();

        if (!Objects.equals(
                request.getSubjectCode(),
                studySubjectCode)) {

            throw new IllegalArgumentException(
                    "선택한 과목과 학습 플랜 과목이 일치하지 않습니다.");
        }

        // 모든 검증을 통과한 학습 정보 반환
        return study;
    }
}
