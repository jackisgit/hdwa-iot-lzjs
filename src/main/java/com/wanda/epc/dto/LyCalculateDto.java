package com.wanda.epc.dto;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author liurs
 * @version 1.0
 * @description 冷源计算vo
 * @date 2023/3/8 17:42:15
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@TableName("ly_calculate")
public class LyCalculateDto {

    private Long id;

    private String name;

    private String classCode;

    @TableField("eqId")
    private String eqId;

    private String paramName;

    /**
     * 业态（大商业 1 冷源 2）
     */
    private Integer businessFormat;


}
