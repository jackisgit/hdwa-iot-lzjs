package com.wanda.epc;

import com.wanda.epc.device.LyCalculateDevice;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * @program:
 * @description: 冷站计算
 * @author: liuruishuo
 * @create: 2023-05-24 15:12
 **/
@Configuration
@EnableScheduling
public class CommonTask {

    @Autowired
    LyCalculateDevice lyCalculateDevice;

    @Scheduled(cron = "0 */1 * * * ?")
    public boolean processData() throws Exception {
        lyCalculateDevice.processData();
        return true;
    }

}
