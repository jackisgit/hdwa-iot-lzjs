package com.wanda.epc;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
@MapperScan("com.wanda.epc.mapper")  //扫描mapper
public class IotEpaApplication {

    public static void main(String[] args)  {
        SpringApplication.run(IotEpaApplication.class, args);
    }

}
