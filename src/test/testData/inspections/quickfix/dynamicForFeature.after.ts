import { Controller, DynamicModule, Module } from '@nestjs/common';

@Module({controllers: [TestController]})
export class SessionModule {
    static forRoot(): DynamicModule {
        return {
            module: SessionModule,
            controllers: [],
        };
    }

    static forFeature(): DynamicModule {
        return {
            module: SessionModule,
        };
    }
}

@Controller()
export class TestController {}
