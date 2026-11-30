import {DynamicModule, Injectable, Module} from '@nestjs/common';

function build(): unknown[] {
    return [];
}

@Module({
    providers: build(),
})
export class SessionModule {
    static forRoot(): DynamicModule {
        const providers: any[] = [ExtraService];

        return {
            module: SessionModule,
            providers,
        };
    }
}

@Injectable()
export class ExtraService {}
