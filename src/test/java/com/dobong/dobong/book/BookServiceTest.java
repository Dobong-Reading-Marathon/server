package com.dobong.dobong.book;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.enrollment.EnrollmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class BookServiceTest {
    private static final Long USER_ID = 7L;
    /** 서비스 테스트는 검증을 거치지 않으니, 등록번호는 항상 정상값을 넣는다 */
    private static final String REG_NO = "EM0000001";

    private BookRepository bookRepository;
    private EnrollmentBookRepository enrollmentBookRepository;
    private EnrollmentRepository enrollmentRepository;
    private BookService bookService;

    @BeforeEach
    void setUp(){
        bookRepository = mock(BookRepository.class);
        enrollmentBookRepository = mock(EnrollmentBookRepository.class);
        enrollmentRepository = mock(EnrollmentRepository.class);
        bookService = new BookService(bookRepository,enrollmentBookRepository,enrollmentRepository);

        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));
        when(enrollmentBookRepository.save(any(EnrollmentBook.class))).thenAnswer(inv -> inv.getArgument(0));
        when(enrollmentBookRepository.existsByEnrollmentIdAndBookId(any(), any())).thenReturn(false);
        // 기본값 : enrollmentId 1은 USER_ID 본인의 참가 신청
        when(enrollmentRepository.existsByIdAndUserId(1L, USER_ID)).thenReturn(true);
    }

    @Test
    @DisplayName("아동도서 여부를 보내지 않으면 false")
    void childrenDefaultsToFalse(){
        BookRegisterRequest request = new BookRegisterRequest(
                1L ,"어린왕자","생택쥐페리",100,
                null,null,null,
                REG_NO,null,null,
                null,null,null);

        EnrollmentBookResponse response = bookService.register(USER_ID, request);

        assertThat(response.children()).isFalse();
    }

    @Test
    @DisplayName("아동도서 여부를 보내면 True")
    void childrenDefaultsTrue(){
        BookRegisterRequest request = new BookRegisterRequest(
                1L ,"어린왕자","생택쥐페리",100,
                null,null,null,
                REG_NO,null,null,
                true,null,null);

        EnrollmentBookResponse response = bookService.register(USER_ID, request);

        assertThat(response.children()).isTrue();
    }

    @Test
    @DisplayName("내 참가 신청이면 등록에 성공한다")
    void registerSucceedsForOwnEnrollment(){
        BookRegisterRequest request = new BookRegisterRequest(
                1L ,"어린왕자","생택쥐페리",100,
                null,null,null,
                REG_NO,null,null,
                null,null,null);

        EnrollmentBookResponse response = bookService.register(USER_ID, request);

        assertThat(response).isNotNull();
        verify(bookRepository).save(any(Book.class));
        verify(enrollmentBookRepository).save(any(EnrollmentBook.class));
    }

    @Test
    @DisplayName("등록번호를 저장하고, 등록번호가 있으니 도서관 소장 도서로 저장한다")
    void registerSavesRegistrationNoAsLibraryOwned(){
        BookRegisterRequest request = new BookRegisterRequest(
                1L ,"어린왕자","생택쥐페리",100,
                null,null,null,
                REG_NO,null,null,
                null,null,null);

        bookService.register(USER_ID, request);

        org.mockito.ArgumentCaptor<EnrollmentBook> captor = org.mockito.ArgumentCaptor.forClass(EnrollmentBook.class);
        verify(enrollmentBookRepository).save(captor.capture());
        assertThat(captor.getValue().getRegistrationNo()).isEqualTo(REG_NO);
        assertThat(captor.getValue().isLibraryOwned()).isTrue();
    }

    @Test
    @DisplayName("등록번호 입력 방식을 보내면 그대로 저장한다")
    void registerSavesRegistrationInputType(){
        bookService.register(USER_ID, withInputType(RegistrationInputType.MANUAL));
        bookService.register(USER_ID, withInputType(RegistrationInputType.PHOTO));

        org.mockito.ArgumentCaptor<EnrollmentBook> captor = org.mockito.ArgumentCaptor.forClass(EnrollmentBook.class);
        verify(enrollmentBookRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(EnrollmentBook::getRegistrationInputType)
                .containsExactly(RegistrationInputType.MANUAL, RegistrationInputType.PHOTO);
    }

    @Test
    @DisplayName("등록번호 입력 방식을 보내지 않아도 등록되고 null로 저장한다")
    void registerWithoutInputTypeStoresNull(){
        bookService.register(USER_ID, withInputType(null));

        org.mockito.ArgumentCaptor<EnrollmentBook> captor = org.mockito.ArgumentCaptor.forClass(EnrollmentBook.class);
        verify(enrollmentBookRepository).save(captor.capture());
        assertThat(captor.getValue().getRegistrationInputType()).isNull();
    }

    @Test
    @DisplayName("남의 참가 신청이면 404 ENROLLMENT_NOT_FOUND이고 아무것도 저장하지 않는다")
    void registerFailsForOthersEnrollment(){
        // enrollmentId 2는 다른 사용자의 것 : USER_ID 기준으로는 존재하지 않음
        when(enrollmentRepository.existsByIdAndUserId(2L, USER_ID)).thenReturn(false);
        BookRegisterRequest request = new BookRegisterRequest(
                2L ,"어린왕자","생택쥐페리",100,
                "9788937460470",null,null,
                REG_NO,null,null,
                null,null,null);

        assertThatThrownBy(() -> bookService.register(USER_ID, request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("ENROLLMENT_NOT_FOUND");
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });

        verifyNoInteractions(bookRepository, enrollmentBookRepository);
    }

    @Test
    @DisplayName("없는 참가 신청이면 404 ENROLLMENT_NOT_FOUND이고 아무것도 저장하지 않는다")
    void registerFailsForMissingEnrollment(){
        when(enrollmentRepository.existsByIdAndUserId(999L, USER_ID)).thenReturn(false);
        BookRegisterRequest request = new BookRegisterRequest(
                999L ,"어린왕자","생택쥐페리",100,
                null,null,null,
                REG_NO,null,null,
                null,null,null);

        assertThatThrownBy(() -> bookService.register(USER_ID, request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("ENROLLMENT_NOT_FOUND");
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });

        verify(bookRepository, never()).save(any(Book.class));
        verify(enrollmentBookRepository, never()).save(any(EnrollmentBook.class));
    }

    @Test
    @DisplayName("표지가 있는 등록은 Book에 표지를 저장한다")
    void registerSavesCoverUrl(){
        BookRegisterRequest request = withCover("9788937460470", "https://image.yes24.com/a.jpg");

        bookService.register(USER_ID, request);

        org.mockito.ArgumentCaptor<Book> captor = org.mockito.ArgumentCaptor.forClass(Book.class);
        verify(bookRepository).save(captor.capture());
        assertThat(captor.getValue().getCoverUrl()).isEqualTo("https://image.yes24.com/a.jpg");
    }

    @Test
    @DisplayName("표지가 없거나 빈 문자열이면 null로 저장한다")
    void registerWithoutCoverStoresNull(){
        bookService.register(USER_ID, withCover(null, null));
        bookService.register(USER_ID, withCover(null, ""));

        org.mockito.ArgumentCaptor<Book> captor = org.mockito.ArgumentCaptor.forClass(Book.class);
        verify(bookRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(b -> assertThat(b.getCoverUrl()).isNull());
    }

    @Test
    @DisplayName("같은 ISBN의 기존 책에 표지가 없으면 새 표지로 채운다")
    void reuseFillsMissingCover(){
        Book existing = new Book("9788937460470","어린왕자","생택쥐페리",null,null,100,false,null);
        when(bookRepository.findByIsbn("9788937460470")).thenReturn(Optional.of(existing));

        bookService.register(USER_ID, withCover("9788937460470", "https://image.yes24.com/new.jpg"));

        assertThat(existing.getCoverUrl()).isEqualTo("https://image.yes24.com/new.jpg");
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    @DisplayName("같은 ISBN의 기존 책에 표지가 이미 있으면 유지한다")
    void reuseKeepsExistingCover(){
        Book existing = new Book("9788937460470","어린왕자","생택쥐페리",null,null,100,false,"https://image.yes24.com/old.jpg");
        when(bookRepository.findByIsbn("9788937460470")).thenReturn(Optional.of(existing));

        bookService.register(USER_ID, withCover("9788937460470", "https://image.yes24.com/new.jpg"));

        assertThat(existing.getCoverUrl()).isEqualTo("https://image.yes24.com/old.jpg");
    }

    private BookRegisterRequest withCover(String isbn, String coverUrl){
        return new BookRegisterRequest(1L,"어린왕자","생택쥐페리",100,
                isbn,null,null,
                REG_NO,null,null,
                null,coverUrl,null);
    }

    private BookRegisterRequest withInputType(RegistrationInputType inputType){
        return new BookRegisterRequest(1L,"어린왕자","생택쥐페리",100,
                null,null,null,
                REG_NO,null,null,
                null,null,inputType);
    }
}