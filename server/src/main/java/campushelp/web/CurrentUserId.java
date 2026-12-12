package campushelp.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记控制器方法参数为当前登录用户编号。
 * 值取自 Session，客户端提交的同名参数不参与。
 * 未登录时注入 null，由 Service 统一抛 UnauthorizedException，保证 401 语义只有一处。
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentUserId {
}
