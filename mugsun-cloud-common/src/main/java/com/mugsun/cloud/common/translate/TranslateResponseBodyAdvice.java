package com.mugsun.cloud.common.translate;

import com.mugsun.core.tool.api.R;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 响应体自动批量回显切面：仅拦截返回 {@link R} 的控制器响应，委托 {@link BatchTranslator}
 * 一次性批量填充带有 {@link Translate} 注解的展示字段；未标注注解的对象走 O(1) 缓存快路径零开销跳过。
 */
@RestControllerAdvice
public class TranslateResponseBodyAdvice implements ResponseBodyAdvice<Object> {

	private final BatchTranslator translator;

	public TranslateResponseBodyAdvice(BatchTranslator translator) {
		this.translator = translator;
	}

	@Override
	public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
		return R.class.isAssignableFrom(returnType.getParameterType());
	}

	@Override
	public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
								  Class<? extends HttpMessageConverter<?>> selectedConverterType,
								  ServerHttpRequest request, ServerHttpResponse response) {
		if (body instanceof R<?> r && r.getData() != null) {
			translator.translate(r.getData());
		}
		return body;
	}
}
