package blog.furina.links.common;

import cn.dev33.satoken.exception.NotLoginException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

@RestControllerAdvice
// 优先保留字段级校验信息，Spring Boot 的默认 ProblemDetail 只返回通用错误。
@Order(-1)
public class ApiErrors {
    @ExceptionHandler(ApiException.class)
    ProblemDetail handleApiException(ApiException exception) {
        return ProblemDetail.forStatusAndDetail(exception.status(), exception.getMessage());
    }

    @ExceptionHandler(NotLoginException.class)
    ProblemDetail handleNotLogin() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "请先登录管理员账号");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ProblemDetail handleDuplicate() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "该记录已存在或已处理");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleInvalidBody(MethodArgumentNotValidException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "请求字段校验失败");
        problem.setProperty("errors", exception.getFieldErrors().stream()
                // 提交请求内部复用 FFLink 的校验，响应字段名仍对应扁平的请求体。
                .map(error -> new FieldError(error.getField().replaceFirst("^(?:submission\\.(?:link\\.)?|link\\.)", ""),
                        error.getDefaultMessage()))
                .toList());
        return problem;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail handleInvalidParameters() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "请求参数超出允许范围");
    }

    // Spring 6.1 起路径变量和请求参数上的约束不再抛 ConstraintViolationException。
    @ExceptionHandler(HandlerMethodValidationException.class)
    ProblemDetail handleInvalidMethodParameters() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "请求参数超出允许范围");
    }

    private record FieldError(String field, String message) {}
}
