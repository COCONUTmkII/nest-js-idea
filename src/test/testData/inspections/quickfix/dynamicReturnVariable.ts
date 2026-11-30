import {Controller, DynamicModule, Module} from '@nestjs/common';

function build(): unknown[] {
    return [];
}

@Module({
    controllers: build(),
})
export class SessionModule {
    static forRoot(): DynamicModule {
        const result = {
            module: SessionModule,
            controllers: [],
        };
        return result;
    }
}

@Controller()
export class Test<caret>Controller {}
