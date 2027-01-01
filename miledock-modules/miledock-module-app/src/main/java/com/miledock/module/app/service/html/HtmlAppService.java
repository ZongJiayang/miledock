package com.miledock.module.app.service.html;

import com.miledock.module.app.controller.client.html.vo.HtmlAppRespVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 管理当前平台用户的单文件 HTML 应用。 */
public interface HtmlAppService {
    /** 同时指定应用中心编码和名称时保存或替换当前用户的对应作品，均省略时创建独立作品。 */
    HtmlAppRespVO upload(List<MultipartFile> files, String centerCode, String name);

    /** 按创建时间倒序列出当前用户可运行的作品摘要。 */
    List<HtmlAppRespVO> list();

    /**
     * 查找当前账号可运行的应用摘要，不写入任何状态。
     *
     * @param appCode 网页应用编码
     * @return 最新摘要，不含正文及资源
     * @throws com.miledock.framework.common.exception.ServiceException 账号无效或应用不可访问
     */
    HtmlAppRespVO summary(String appCode);

    /** 按应用编码取得当前用户可运行的作品及正文。 */
    HtmlAppRespVO get(String appCode);
}
