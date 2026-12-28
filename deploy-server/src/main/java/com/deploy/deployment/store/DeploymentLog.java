package com.deploy.deployment.store;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;
import lombok.Data;

@Data
@TableName("deployment_log")
public class DeploymentLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String taskId;
    private String step;
    private String message;
    private OffsetDateTime createdAt;
}
