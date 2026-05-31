package com.chile.chileojcodesandbox.service;

import com.chile.chileojcodesandbox.model.ExecuteCodeRequest;
import com.chile.chileojcodesandbox.model.ExecuteCodeResponse;

public interface CodeSandbox {

    /**
     * 执行代码
     * @param executeCodeRequest
     * @return
     */
    ExecuteCodeResponse executeCode(ExecuteCodeRequest executeCodeRequest);

}
