package campushelp.web;

import java.security.MessageDigest;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/learning")
public class LearningController {

    @GetMapping("/hello")
    public Map<String, String> hello() {
        return Map.of("message", "Hello, campus help!");
    }

    // 练习：增加 GET /learning/project，返回项目名称和今天的目标。
    @GetMapping("/project")
    public Map<String, String> project() {
        return Map.of(
                "projectName", "校内帮",
                "todayGoal", "保存并查询工单"
        );
    }
}

