import { Controller, DynamicModule, Module } from '@nestjs/common';

@Module({
    imports: [],
})
export class SessionModule {
    static forRoot(): DynamicModule {
        return {
            module: SessionModule,
            providers: [SessionService],
        };
    }
}

@Controller()
export class Test<caret>Controller {}
